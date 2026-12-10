package com.pulsewatch;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.env.MockEnvironment;

class ProductionConfigResolutionTest {

    @Test
    void prodDatasourceResolvesFromRenderComponentEnvironmentVariables() throws Exception {
        Properties prodProps = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));
        MockEnvironment env = new MockEnvironment();
        prodProps.forEach((k, v) -> env.setProperty(String.valueOf(k), String.valueOf(v)));

        env.setProperty("DB_HOST", "dpg-render-host-a.oregon-postgres.render.com");
        env.setProperty("DB_PORT", "5432");
        env.setProperty("DB_NAME", "pulsewatch");
        env.setProperty("DB_USERNAME", "pulsewatch_user");
        env.setProperty("DB_PASSWORD", "test-secret");

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://dpg-render-host-a.oregon-postgres.render.com:5432/pulsewatch");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("pulsewatch_user");
        assertThat(env.getProperty("spring.h2.console.enabled")).isEqualTo("false");
    }

    @Test
    void prodDatasourcePrefersExplicitDbUrlWhenProvided() throws Exception {
        Properties prodProps = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"));
        MockEnvironment env = new MockEnvironment();
        prodProps.forEach((k, v) -> env.setProperty(String.valueOf(k), String.valueOf(v)));

        env.setProperty("DB_URL", "jdbc:postgresql://postgres:5432/pulsewatch");
        env.setProperty("DB_USERNAME", "pulsewatch_user");
        env.setProperty("DB_PASSWORD", "test-secret");

        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:postgresql://postgres:5432/pulsewatch");
    }

    @Test
    void baseConfigBindsServerPortFromRenderPortVariable() throws Exception {
        Properties baseProps = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        MockEnvironment env = new MockEnvironment();
        baseProps.forEach((k, v) -> env.setProperty(String.valueOf(k), String.valueOf(v)));

        env.setProperty("PORT", "10000");
        env.setProperty("SPRING_PROFILES_ACTIVE", "prod");

        assertThat(env.getProperty("server.port")).isEqualTo("10000");
        assertThat(env.getProperty("spring.profiles.active")).isEqualTo("prod");
    }
}
