package com.iaimagenes.backend.cuenta;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

/**
 * Sesión con cookie HttpOnly y protección CSRF (Angular copia la cookie XSRF-TOKEN en una cabecera).
 * Se puede practicar e identificar imágenes sin cuenta; solo el progreso exige haber entrado.
 */
@Configuration
public class SeguridadConfig {

    @Bean
    SecurityFilterChain seguridad(HttpSecurity http) throws Exception {
        return http
                .csrf(csrf -> csrf.spa()
                        // No usa la sesión ni guarda nada: se puede llamar desde fuera del portal
                        .ignoringRequestMatchers("/api/predict"))
                .authorizeHttpRequests(rutas -> rutas
                        .requestMatchers(HttpMethod.GET, "/api/practica/progreso").authenticated()
                        .anyRequest().permitAll())
                .formLogin(entrada -> entrada
                        .loginProcessingUrl("/api/cuenta/entrar")
                        .usernameParameter("email")
                        .passwordParameter("clave")
                        .successHandler((peticion, respuesta, quien) -> respuesta.setStatus(HttpStatus.NO_CONTENT.value()))
                        .failureHandler((peticion, respuesta, error) -> respuesta.setStatus(HttpStatus.UNAUTHORIZED.value())))
                .logout(salida -> salida
                        .logoutUrl("/api/cuenta/salir")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                // Sin sesión, 401 en vez de la página de login de Spring
                .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .build();
    }

    @Bean
    PasswordEncoder codificador() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    Clock reloj() {
        return Clock.systemUTC();
    }
}
