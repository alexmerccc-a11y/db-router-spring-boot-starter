package cn.bugstack.middleware.db.router.util;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertyResolver;


/**
 * Spring Boot 配置绑定兼容工具。
 *
 * <p>这个 starter 希望同时兼容 Spring Boot 1.x 和 2.x，但两个版本读取“某个前缀下的所有子配置”
 * 的 API 不一样：</p>
 *
 * <ul>
 *     <li>Spring Boot 1.x 常用 {@code org.springframework.boot.bind.RelaxedPropertyResolver}</li>
 *     <li>Spring Boot 2.x 改为 {@code org.springframework.boot.context.properties.bind.Binder}</li>
 * </ul>
 *
 * <p>为了避免代码直接编译绑定到某一个 Spring Boot 版本，这里用反射判断当前运行环境中有哪些类，
 * 再调用对应版本的 API。</p>
 */
public class PropertyUtil {

    /**
     * 当前 Spring Boot 主版本标记。
     *
     * <p>默认按 1.x 处理；如果找不到 Boot 1.x 的 RelaxedPropertyResolver，
     * 就认为运行在 Boot 2.x 环境。</p>
     */
    private static int springBootVersion = 1;

    static {
        try {
            /*
             * RelaxedPropertyResolver 是 Spring Boot 1.x 的类。
             * Spring Boot 2.x 中这个类已经不存在，所以 ClassNotFoundException
             * 可以作为切换到 Binder API 的判断依据。
             */
            Class.forName("org.springframework.boot.bind.RelaxedPropertyResolver");
        } catch (ClassNotFoundException e) {
            springBootVersion = 2;
        }
    }

    /**
     * Spring Boot 1.x is compatible with Spring Boot 2.x by Using Java Reflect.
     *
     * <p>{@link Environment} 是 Spring 的配置环境对象，里面聚合了配置文件、环境变量、
     * JVM 参数等 PropertySource。这个方法根据当前 Boot 版本，把 prefix 下的配置绑定成
     * targetClass 指定的类型。</p>
     *
     * @param environment : the environment context
     * @param prefix : the prefix part of property key
     * @param targetClass : the target class type of result
     * @param <T> : refer to @param targetClass
     * @return T
     */
    @SuppressWarnings("unchecked")
    public static <T> T handle(final Environment environment, final String prefix, final Class<T> targetClass) {
        switch (springBootVersion) {
            case 1:
                return (T) v1(environment, prefix);
            default:
                return (T) v2(environment, prefix, targetClass);
        }
    }

    /**
     * Spring Boot 1.x 的配置读取方式。
     *
     * <p>{@code RelaxedPropertyResolver#getSubProperties(prefix)} 会返回 prefix 下的子属性 Map。
     * 例如 prefix 为 router.jdbc.datasource.db01. 时，可得到 url、username、password 等键值。</p>
     */
    private static Object v1(final Environment environment, final String prefix) {
        try {
            Class<?> resolverClass = Class.forName("org.springframework.boot.bind.RelaxedPropertyResolver");
            Constructor<?> resolverConstructor = resolverClass.getDeclaredConstructor(PropertyResolver.class);
            Method getSubPropertiesMethod = resolverClass.getDeclaredMethod("getSubProperties", String.class);
            Object resolverObject = resolverConstructor.newInstance(environment);
            String prefixParam = prefix.endsWith(".") ? prefix : prefix + ".";
            return getSubPropertiesMethod.invoke(resolverObject, prefixParam);
        } catch (final ClassNotFoundException | NoSuchMethodException | SecurityException | InstantiationException
                | IllegalAccessException | IllegalArgumentException | InvocationTargetException ex) {
            throw new RuntimeException(ex.getMessage(), ex);
        }
    }

    /**
     * Spring Boot 2.x 的配置绑定方式。
     *
     * <p>{@code Binder.get(environment)} 会基于 Spring 的 Environment 创建绑定器；
     * {@code bind(prefix, targetClass)} 会把 prefix 下的配置绑定为目标类型。
     * 本项目传入的是 {@code Map.class}，所以会得到一个包含 url、username、password 的 Map。</p>
     *
     * <p>这里通过反射调用 Binder，是为了让同一份源码在 Boot 1.x 编译环境下也不直接依赖
     * Boot 2.x 的类。</p>
     */
    private static Object v2(final Environment environment, final String prefix, final Class<?> targetClass) {
        try {
            Class<?> binderClass = Class.forName("org.springframework.boot.context.properties.bind.Binder");
            Method getMethod = binderClass.getDeclaredMethod("get", Environment.class);
            Method bindMethod = binderClass.getDeclaredMethod("bind", String.class, Class.class);
            Object binderObject = getMethod.invoke(null, environment);
            String prefixParam = prefix.endsWith(".") ? prefix.substring(0, prefix.length() - 1) : prefix;
            Object bindResultObject = bindMethod.invoke(binderObject, prefixParam, targetClass);
            Method resultGetMethod = bindResultObject.getClass().getDeclaredMethod("get");
            return resultGetMethod.invoke(bindResultObject);
        } catch (final ClassNotFoundException | NoSuchMethodException | SecurityException | IllegalAccessException
                | IllegalArgumentException | InvocationTargetException ex) {
            throw new RuntimeException(ex.getMessage(), ex);
        }
    }

}
