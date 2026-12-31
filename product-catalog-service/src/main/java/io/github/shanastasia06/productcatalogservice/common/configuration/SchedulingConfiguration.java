package io.github.shanastasia06.productcatalogservice.common.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Switches on processing of <code>@Scheduled</code>
 */
@Configuration
@EnableScheduling
class SchedulingConfiguration {
}
