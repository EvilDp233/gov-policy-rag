package com.govrag.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI govPolicyRagOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("GovPolicyRAG API")
                        .version("1.0.0")
                        .description("政企制度合规智能问答与审计平台 REST API（JWT + RBAC + 脱敏审计 + 离线评测）"))
                .addSecurityItem(new SecurityRequirement().addList("BearerJWT"))
                .components(new Components().addSecuritySchemes("BearerJWT",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")));
    }
}
