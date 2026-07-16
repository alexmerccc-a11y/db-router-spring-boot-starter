package cn.bugstack.middleware.db.router.config;

import cn.bugstack.middleware.db.router.DBRouterConfig;
import cn.bugstack.middleware.db.router.dynamic.DynamicDataSource;
import cn.bugstack.middleware.db.router.util.PropertyUtil;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DataSourceBuilder;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;


/**
 * 数据源自动配置类，是这个 starter 接入 Spring Boot 的核心入口。
 *
 * <p>Spring Boot 会根据 {@code META-INF/spring.factories} 中的
 * {@code org.springframework.boot.autoconfigure.EnableAutoConfiguration}
 * 配置，把这个类加入自动配置流程。业务项目只要引入 starter，Spring Boot
 * 就会尝试创建这个配置类，不需要业务代码手动实例化。</p>
 *
 * <p>{@link Configuration} 是 Spring 提供的配置类注解。被它标记的类本身会成为
 * Spring 容器里的一个 Bean，同时类中的 {@link Bean} 方法会被 Spring 调用，
 * 方法返回值也会注册成 Bean。</p>
 *
 * <p>{@link EnvironmentAware} 是 Spring 的 Aware 回调接口。Spring 在创建这个
 * 配置 Bean 时，会把 {@link Environment} 对象回调给 {@link #setEnvironment(Environment)}。
 * {@code Environment} 是 Spring 对配置来源的统一抽象，可以读取 application.yml、
 * application.properties、环境变量、JVM 参数等配置。</p>
 */
@Configuration
public class DataSourceAutoConfig implements EnvironmentAware {

    /**
     * 保存所有分库数据源的配置。
     *
     * <p>外层 key 是配置中的数据源名称，例如 db01、db02。
     * 内层 Map 是这个数据源的连接属性，例如 url、username、password。</p>
     */
    private Map<String, Map<String, Object>> dataSourceMap = new HashMap<>();

    /**
     * 分库数量。来自配置项 router.jdbc.datasource.dbCount。
     */
    private int dbCount;

    /**
     * 每个库中的分表数量。来自配置项 router.jdbc.datasource.tbCount。
     */
    private int tbCount;

    /**
     * 把分库分表数量注册成 Spring Bean，供路由切面 {@code DBRouterJoinPoint} 注入使用。
     *
     * <p>{@link Bean} 是 Spring 提供的方法级注解。Spring 容器启动时会调用这个方法，
     * 并把返回的 {@link DBRouterConfig} 放入 IOC 容器。后续其他 Spring Bean 可以通过
     * {@code @Autowired}、构造器注入等方式拿到它。</p>
     */
    @Bean
    public DBRouterConfig dbRouterConfig() {
        return new DBRouterConfig(dbCount, tbCount);
    }

    /**
     * 注册真正交给 MyBatis、JdbcTemplate、事务管理器使用的 DataSource。
     *
     * <p>{@link DataSource} 是 JDBC 标准接口，不是 Spring 自己定义的接口。
     * Spring、MyBatis、事务管理器最终都会通过它获取数据库连接。</p>
     *
     * <p>这里返回的 {@link DynamicDataSource} 继承了 Spring JDBC 提供的
     * {@code AbstractRoutingDataSource}。它不是单个固定数据库连接池，而是一个路由数据源：
     * 业务执行 SQL 前，Spring 会向这个 DataSource 要连接；DataSource 再根据当前线程里的
     * 路由 key，从 {@code targetDataSources} 中选择 db01、db02 等真实数据源。</p>
     */
    @Bean
    public DataSource dataSource() {
        // 创建数据源
        Map<Object, Object> targetDataSources = new HashMap<>();
        for (String dbInfo : dataSourceMap.keySet()) {
            Map<String, Object> objMap = dataSourceMap.get(dbInfo);
            /*
             * DriverManagerDataSource 是 Spring JDBC 提供的一个简单 DataSource 实现。
             * 它每次获取连接时都会通过 JDBC DriverManager 新建连接，不带连接池能力。
             * 在 starter 示例里它足够直观；真实生产项目通常会换成 HikariCP、Druid 等连接池。
             */
            targetDataSources.put(dbInfo, new DriverManagerDataSource(objMap.get("url").toString(), objMap.get("username").toString(), objMap.get("password").toString()));
        }
        // 设置数据源
        DynamicDataSource dynamicDataSource = new DynamicDataSource();
        /*
         * setTargetDataSources 来自 Spring 的 AbstractRoutingDataSource。
         * Map 的 key 必须和 DynamicDataSource.determineCurrentLookupKey() 返回值一致。
         * 例如当前线程路由到 db01，这里就必须存在 key 为 "db01" 的真实数据源。
         */
        dynamicDataSource.setTargetDataSources(targetDataSources);
        return dynamicDataSource;
    }

    /**
     * Spring 在创建配置类 Bean 时回调的方法，用来读取业务项目里的路由配置。
     *
     * <p>这里读取的配置前缀是 {@code router.jdbc.datasource.}，典型配置形态是：</p>
     *
     * <pre>
     * router.jdbc.datasource.dbCount=2
     * router.jdbc.datasource.tbCount=32
     * router.jdbc.datasource.list=db01,db02
     * router.jdbc.datasource.db01.url=...
     * router.jdbc.datasource.db01.username=...
     * router.jdbc.datasource.db01.password=...
     * </pre>
     *
     * <p>{@link Environment#getProperty(String)} 是 Spring 提供的通用配置读取方法。
     * {@link PropertyUtil#handle(Environment, String, Class)} 进一步把某个前缀下的子配置
     * 绑定成 Map，以兼容 Spring Boot 1.x 和 2.x 的不同绑定 API。</p>
     */
    @Override
    public void setEnvironment(Environment environment) {
        String prefix = "router.jdbc.datasource.";

        dbCount = Integer.valueOf(environment.getProperty(prefix + "dbCount"));
        tbCount = Integer.valueOf(environment.getProperty(prefix + "tbCount"));

        String dataSources = environment.getProperty(prefix + "list");
        for (String dbInfo : dataSources.split(",")) {
            Map<String, Object> dataSourceProps = PropertyUtil.handle(environment, prefix + dbInfo, Map.class);
            dataSourceMap.put(dbInfo, dataSourceProps);
        }
    }

}
