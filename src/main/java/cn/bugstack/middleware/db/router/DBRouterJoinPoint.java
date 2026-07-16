package cn.bugstack.middleware.db.router;

import cn.bugstack.middleware.db.router.annotation.DBRouter;
import org.apache.commons.beanutils.BeanUtils;
import org.apache.commons.lang.StringUtils;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;


/**
 * 分库分表路由切面。
 *
 * <p>{@link Aspect} 是 AspectJ 提供、Spring AOP 识别的注解。加上它后，这个类会被当作切面类，
 * 里面的 {@link Pointcut}、{@link Around} 等通知才会生效。</p>
 *
 * <p>{@link Component} 是 Spring 的组件注解。只有当这个类被 Spring 扫描或显式注册成 Bean 后，
 * Spring AOP 才能为匹配的业务 Bean 创建代理，并在方法调用前后执行这里的路由逻辑。
 * 作为 starter 使用时，要注意切面类必须进入业务应用的 Spring 容器。</p>
 *
 * <p>这个切面的职责是：在带有 {@link DBRouter} 注解的方法执行前，根据注解指定的业务字段计算
 * dbIdx 和 tbIdx，把结果放入 {@link DBContextHolder}；目标方法执行完后再清理 ThreadLocal。</p>
 */
@Aspect
@Component("db-router-point")
public class DBRouterJoinPoint {

    private Logger logger = LoggerFactory.getLogger(DBRouterJoinPoint.class);

    /**
     * Spring 自动注入的路由配置。
     *
     * <p>{@link Autowired} 是 Spring 的依赖注入注解。这里要求容器中存在一个
     * {@link DBRouterConfig} Bean。该 Bean 来自 {@code DataSourceAutoConfig#dbRouterConfig()}。</p>
     */
    @Autowired
    private DBRouterConfig dbRouterConfig;

    /**
     * 定义切点：拦截所有方法上标注了 {@link DBRouter} 的调用。
     *
     * <p>{@link Pointcut} 只负责声明“哪些连接点需要被拦截”，它本身不执行业务逻辑。</p>
     *
     * <p>这里使用的是 AspectJ 表达式 {@code @annotation(...)}，匹配的是“方法上有注解”的场景。
     * 虽然 {@link DBRouter} 的 {@code @Target} 同时允许标在类和方法上，但当前切点只处理方法级注解。</p>
     */
    @Pointcut("@annotation(cn.bugstack.middleware.db.router.annotation.DBRouter)")
    public void aopPoint() {
    }

    /**
     * 环绕通知：在目标方法执行前计算路由，在目标方法执行后清理路由上下文。
     *
     * <p>{@link Around} 是 Spring AOP 中能力最强的通知类型。它拿到
     * {@link ProceedingJoinPoint} 后，可以决定是否继续执行目标方法、何时执行目标方法、
     * 以及如何处理返回值或异常。</p>
     *
     * <p>表达式 {@code aopPoint() && @annotation(dbRouter)} 有两个作用：
     * 第一，复用上面定义的切点；第二，把目标方法上的 {@link DBRouter} 注解对象绑定到
     * 当前方法参数 {@code dbRouter}，这样就可以读取 {@code dbRouter.key()}。</p>
     */
    @Around("aopPoint() && @annotation(dbRouter)")
    public Object doRouter(ProceedingJoinPoint jp, DBRouter dbRouter) throws Throwable {
        String dbKey = dbRouter.key();
        if (StringUtils.isBlank(dbKey)) throw new RuntimeException("annotation DBRouter key is null！");
        /*
         * 计算路由字段值。
         * 例如 @DBRouter(key = "userId") 表示从目标方法参数对象中读取 userId 属性，
         * 然后用 userId 的 hash 值决定落到哪个库、哪张表。
         */
        String dbKeyAttr = getAttrValue(dbKey, jp.getArgs());
        int size = dbRouterConfig.getDbCount() * dbRouterConfig.getTbCount();
        /*
         * 扰动函数。
         * hashCode 高 16 位和低 16 位异或，可以让高位信息也参与低位计算。
         * (size - 1) & hash 要求 size 最好是 2 的幂；如果不是 2 的幂，分布可能不均匀。
         */
        int idx = (size - 1) & (dbKeyAttr.hashCode() ^ (dbKeyAttr.hashCode() >>> 16));
        /*
         * 库表索引。
         * dbIdx 从 1 开始，最终会格式化为 01、02，用来拼出 db01、db02。
         * tbIdx 从 0 开始，最终会格式化为 00、01，用来拼出表后缀。
         */
        int dbIdx = idx / dbRouterConfig.getTbCount() + 1;
        int tbIdx = idx - dbRouterConfig.getTbCount() * (dbIdx - 1);
        /*
         * 设置到 ThreadLocal。
         * 后续目标方法里的 DAO/MyBatis 真正执行 SQL 时，Spring 的 DynamicDataSource
         * 会从 DBContextHolder 读取 dbKey，决定使用哪个真实 DataSource。
         */
        DBContextHolder.setDBKey(String.format("%02d", dbIdx));
        DBContextHolder.setTBKey(String.format("%02d", tbIdx));
        logger.info("数据库路由 method：{} dbIdx：{} tbIdx：{}", getMethod(jp).getName(), dbIdx, tbIdx);
        /*
         * jp.proceed() 会继续执行被代理的目标方法。
         * finally 中清理 ThreadLocal 很关键：Web 容器和线程池会复用线程，
         * 不清理会导致下一个请求复用到上一次请求的路由值。
         */
        try {
            return jp.proceed();
        } finally {
            DBContextHolder.clearDBKey();
            DBContextHolder.clearTBKey();
        }
    }

    /**
     * 获取当前被拦截的目标方法。
     *
     * <p>{@link JoinPoint} 是 AOP 连接点对象，代表一次被代理的方法调用。
     * {@link Signature} 是方法签名的抽象信息；Spring AOP 拦截方法调用时，
     * 这里实际可以转换成 {@link MethodSignature}，再拿到方法名和参数类型。</p>
     */
    private Method getMethod(JoinPoint jp) throws NoSuchMethodException {
        Signature sig = jp.getSignature();
        MethodSignature methodSignature = (MethodSignature) sig;
        return jp.getTarget().getClass().getMethod(methodSignature.getName(), methodSignature.getParameterTypes());
    }

    /**
     * 从目标方法参数中读取路由字段值。
     *
     * <p>{@link BeanUtils#getProperty(Object, String)} 来自 Apache Commons BeanUtils，
     * 它会按照 JavaBean 规范通过 getter 读取属性。例如 attr 为 userId 时，会尝试调用
     * 参数对象的 getUserId() 方法。</p>
     *
     * <p>这个方法会遍历所有入参，直到找到第一个能读取到指定属性的对象。
     * 因此 @DBRouter(key = "...") 通常应指向请求 DTO、实体对象中的字段名。</p>
     */
    public String getAttrValue(String attr, Object[] args) {
        String filedValue = null;
        for (Object arg : args) {
            try {
                if (StringUtils.isNotBlank(filedValue)) break;
                filedValue = BeanUtils.getProperty(arg, attr);
            } catch (Exception e) {
                logger.error("获取路由属性值失败 attr：{}", attr, e);
            }
        }
        return filedValue;
    }

}
