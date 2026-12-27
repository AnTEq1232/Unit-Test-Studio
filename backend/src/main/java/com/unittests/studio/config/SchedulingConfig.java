package com.unittests.studio.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Turns on methods marked with @Scheduled. */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class SchedulingConfig {
}
