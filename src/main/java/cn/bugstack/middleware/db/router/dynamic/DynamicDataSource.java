package cn.bugstack.middleware.db.router.dynamic;

import cn.bugstack.middleware.db.router.DBContextHolder;
import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;


/**
 * 动态路由数据源。
 *
 * <p>{@link AbstractRoutingDataSource} 是 Spring JDBC 提供的抽象类，专门用于“一个
 * DataSource 门面，背后路由到多个真实 DataSource”的场景。</p>
 *
 * <p>Spring 或 MyBatis 调用 {@code dataSource.getConnection()} 时，
 * {@code AbstractRoutingDataSource} 会先调用 {@link #determineCurrentLookupKey()}，
 * 得到当前请求应该使用的数据源 key，然后从 {@code targetDataSources} 中找到对应的真实数据源。</p>
 *
 * <p>本项目的 {@code targetDataSources} 在 {@code DataSourceAutoConfig#dataSource()} 中设置，
 * key 形如 db01、db02。因此这里也必须返回同样格式的 key。</p>
 */
public class DynamicDataSource extends AbstractRoutingDataSource {

    /**
     * 告诉 Spring 当前线程应该使用哪个真实数据源。
     *
     * <p>这个方法不是业务代码主动调用的，而是在 Spring 的
     * {@code AbstractRoutingDataSource} 准备获取连接时被框架回调。</p>
     *
     * <p>如果当前线程没有经过 {@code DBRouterJoinPoint} 设置路由值，
     * {@code DBContextHolder.getDBKey()} 会返回 null，这里会得到 "dbnull"。
     * 当前配置没有设置默认数据源，因此未设置路由时可能找不到目标 DataSource。</p>
     */
    @Override
    protected Object determineCurrentLookupKey() {
        return "db" + DBContextHolder.getDBKey();
    }

}
