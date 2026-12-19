package com.govrag;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.govrag.mapper")
public class GovPolicyRagApplication {
    public static void main(String[] args) {
        SpringApplication.run(GovPolicyRagApplication.class, args);
    }
}
