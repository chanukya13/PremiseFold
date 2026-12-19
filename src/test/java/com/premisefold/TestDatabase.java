package com.premisefold;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

public final class TestDatabase implements AutoCloseable {
    private static final String NAME = "premisefold_test";
    private PostgreSQLContainer container;

    public String[] arguments() {
        String port = System.getenv("PF_TEST_PORT");
        String password;
        if (port == null) {
            password = UUID.randomUUID().toString();
            container = new PostgreSQLContainer("postgres:17")
                    .withDatabaseName(NAME).withUsername(NAME).withPassword(password)
                    .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPortBindings(
                            new PortBinding(Ports.Binding.bindIp("127.0.0.1"), ExposedPort.tcp(5432))));
            container.start();
            port = container.getMappedPort(5432).toString();
        } else {
            password = System.getenv("PF_TEST_PASSWORD");
            if (!port.matches("[0-9]{1,5}") || password == null || password.isBlank()) {
                throw new IllegalStateException("A dedicated PostgreSQL test port and PF_TEST_PASSWORD are required.");
            }
        }
        String schema = "pf_test_" + UUID.randomUUID().toString().replace("-", "");
        String url = "jdbc:postgresql://127.0.0.1:" + port + "/" + NAME + "?currentSchema=" + schema;
        return new String[]{
                "--server.port=0",
                "--spring.datasource.url=" + url,
                "--spring.datasource.username=" + NAME,
                "--spring.datasource.password=" + password,
                "--spring.flyway.url=" + url,
                "--spring.flyway.user=" + NAME,
                "--spring.flyway.password=" + password,
                "--spring.flyway.schemas=" + schema,
                "--spring.flyway.default-schema=" + schema,
                "--logging.level.com.premisefold.exception.GlobalExceptionHandler=OFF"
        };
    }

    @Override
    public void close() {
        if (container != null) {
            container.stop();
        }
    }
}
