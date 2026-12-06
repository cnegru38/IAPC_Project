package com.example.retrievalpre;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
@Configuration
public class JacksonConfiguration {
    @Bean ObjectMapper filterObjectMapper() { return new ObjectMapper(); }
}