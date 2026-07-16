package cn.bugstack.middleware.db.router.annotation;

import java.lang.annotation.*;



/**
 * 分库分表路由注解。
 *
 * <p>业务方法标注 {@code @DBRouter(key = "userId")} 后，
 * {@code DBRouterJoinPoint} 会在方法执行前读取入参对象的 userId 属性，
 * 并根据它计算数据库和分表编号。</p>
 *
 * <p>这里使用的是 Java 标准注解元注解，不是 Spring 注解。但 Spring AOP 会在运行时读取
 * 这些注解信息，所以 {@link RetentionPolicy#RUNTIME} 非常关键。</p>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface DBRouter {

    /**
     * 路由字段名。
     *
     * <p>例如 key = "userId" 时，切面会从目标方法参数中找 getUserId()。
     * 当前切面表达式只匹配方法上的注解，因此推荐把 @DBRouter 写在具体 Mapper/Service 方法上。</p>
     */
    String key() default "";

}
