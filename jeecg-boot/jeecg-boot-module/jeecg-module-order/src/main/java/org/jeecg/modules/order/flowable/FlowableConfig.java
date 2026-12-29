package org.jeecg.modules.order.flowable;

import org.flowable.spring.SpringProcessEngineConfiguration;
import org.flowable.spring.boot.EngineConfigurationConfigurer;
import org.springframework.context.annotation.Configuration;

/** Flowable 8 engine config: Chinese font for diagram labels. */
@Configuration
public class FlowableConfig implements EngineConfigurationConfigurer<SpringProcessEngineConfiguration> {
    @Override
    public void configure(SpringProcessEngineConfiguration configuration) {
        configuration.setActivityFontName("SimSun");
        configuration.setLabelFontName("SimSun");
        configuration.setAnnotationFontName("SimSun");
    }
}