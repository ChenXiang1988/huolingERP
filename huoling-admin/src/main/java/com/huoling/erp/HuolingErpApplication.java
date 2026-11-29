package com.huoling.erp;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.huoling.erp.modules.*.mapper")
public class HuolingErpApplication {

    public static void main(String[] args) {
        SpringApplication.run(HuolingErpApplication.class, args);
    }
}
