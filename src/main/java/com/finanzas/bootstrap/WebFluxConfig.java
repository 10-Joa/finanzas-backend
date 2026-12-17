package com.finanzas.bootstrap;

import com.finanzas.shared.web.CurrentWorkspaceArgumentResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.config.WebFluxConfigurer;
import org.springframework.web.reactive.result.method.annotation.ArgumentResolverConfigurer;

/** Registra el argumento {@code @CurrentWorkspace} de los controladores. */
@Configuration
class WebFluxConfig implements WebFluxConfigurer {

    @Override
    public void configureArgumentResolvers(ArgumentResolverConfigurer configurer) {
        configurer.addCustomResolver(new CurrentWorkspaceArgumentResolver());
    }
}
