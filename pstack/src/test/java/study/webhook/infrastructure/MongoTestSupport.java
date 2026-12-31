package study.webhook.infrastructure;

import org.testcontainers.mongodb.MongoDBContainer;

public final class MongoTestSupport {

    private static final MongoDBContainer MONGO = new MongoDBContainer("mongo:7");

    static {
        MONGO.start();
    }

    private MongoTestSupport() {
    }

    public static String uriFor(String database) {
        return MONGO.getConnectionString() + "/" + database;
    }
}
