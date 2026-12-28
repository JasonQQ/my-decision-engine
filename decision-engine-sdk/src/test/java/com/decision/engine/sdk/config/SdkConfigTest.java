package com.decision.engine.sdk.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SdkConfigTest {

    @Test
    void builderAppliesDefaultsAndValidates() {
        SdkConfig config = SdkConfig.builder().build();

        assertThat(config.getApiUrl()).isEqualTo("http://localhost:8080");
        assertThat(config.getConnectTimeout()).isEqualTo(5000);
        assertThat(config.getReadTimeout()).isEqualTo(30000);
        assertThat(config.getMaxRetries()).isEqualTo(3);
        assertThat(config.getApiVersion()).isEqualTo("v1");
    }

    @Test
    void rejectsInvalidConfigurationAtBuildTime() {
        assertThatThrownBy(() -> SdkConfig.builder().apiUrl("ftp://example.com").build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("http");
        assertThatThrownBy(() -> SdkConfig.builder().apiUrl("not a url").build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SdkConfig.builder().connectTimeout(0).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("connectTimeout");
        assertThatThrownBy(() -> SdkConfig.builder().readTimeout(-1).build())
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("readTimeout");
        assertThatThrownBy(() -> SdkConfig.builder().maxRetries(-1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SdkConfig.builder().apiVersion("v 1").build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SdkConfig.builder().defaultEnvironment("bad env!").build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void builderCarriesOptionalEnvironmentAndAuthToken() {
        SdkConfig config = SdkConfig.builder()
                .apiUrl("https://decision.example.com/")
                .authToken("secret")
                .defaultEnvironment("prod")
                .maxRetries(1)
                .retryInterval(25)
                .build();

        assertThat(config.getAuthToken()).isEqualTo("secret");
        assertThat(config.getDefaultEnvironment()).isEqualTo("prod");
        assertThat(config.getMaxRetries()).isEqualTo(1);
        assertThat(config.getRetryInterval()).isEqualTo(25);
    }
}
