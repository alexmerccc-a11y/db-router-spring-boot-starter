package cn.bugstack.middleware.db.router;


/**
 * 分库分表基础配置。
 *
 * <p>这个对象由 {@code DataSourceAutoConfig#dbRouterConfig()} 通过 Spring 的
 * {@code @Bean} 注册到 IOC 容器，再被路由切面注入使用。</p>
 */
public class DBRouterConfig {

    /**
     * 分库数量，例如 2 表示 db01、db02 两个库。
     */
    private int dbCount;

    /**
     * 每个库中的分表数量，例如 32 表示每个库有 00 到 31 共 32 张表。
     */
    private int tbCount;

    /**
     * 无参构造方法保留给 JavaBean 使用。
     *
     * <p>Spring 做属性绑定、反射创建对象或某些序列化工具处理对象时，通常会要求有无参构造。</p>
     */
    public DBRouterConfig() {
    }

    /**
     * 自动配置类在读取完配置后，通过这个构造方法创建不可缺省的路由配置。
     */
    public DBRouterConfig(int dbCount, int tbCount) {
        this.dbCount = dbCount;
        this.tbCount = tbCount;
    }

    public int getDbCount() {
        return dbCount;
    }

    public void setDbCount(int dbCount) {
        this.dbCount = dbCount;
    }

    public int getTbCount() {
        return tbCount;
    }

    public void setTbCount(int tbCount) {
        this.tbCount = tbCount;
    }

}
