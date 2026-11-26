package com.cleanflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Точка запуска REST API химчистки. */
@SpringBootApplication
public class CleanFlowApplication {
    /** Создаёт экземпляр конфигурации, которую загружает Spring Boot. */
    public CleanFlowApplication() {}
    /**
     * Запускает приложение Spring Boot.
     * @param args параметры запуска Spring Boot
     */
    public static void main(String[] args) {
        SpringApplication.run(CleanFlowApplication.class, args);
    }
}
