package com.example.evm.autoconfigure;

import com.example.evm.core.EvmHealthIndicator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class EvmHealthAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(EvmAutoConfiguration.class,
                    EvmHealthAutoConfiguration.class));

    @Test
    void registersHealthIndicatorWhenActuatorIsPresent() {
        this.contextRunner.run((context) -> assertThat(context).hasSingleBean(EvmHealthIndicator.class));
    }

    @Test
    void doesNotRegisterHealthIndicatorWhenAutoConfigurationIsDisabled() {
        this.contextRunner.withPropertyValues("web3.evm.enabled=false")
                .run((context) -> assertThat(context).doesNotHaveBean(EvmHealthIndicator.class));
    }
}
