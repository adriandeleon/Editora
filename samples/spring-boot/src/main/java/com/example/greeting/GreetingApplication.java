package com.example.greeting;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
public class GreetingApplication {

    public static void main(String[] args) {
        SpringApplication.run(GreetingApplication.class, args);
    }
}

@Service
class GreetingService {

    @Value("${greeting.template:Hello, %s!}")
    private String template;

    String greet(String name) {
        return template.formatted(name);
    }
}

@RestController
class GreetingController {

    private final GreetingService service;

    GreetingController(GreetingService service) {
        this.service = service;
    }

    @GetMapping("/greeting")
    String greeting(@RequestParam(defaultValue = "World") String name) {
        return service.greet(name);
    }
}
