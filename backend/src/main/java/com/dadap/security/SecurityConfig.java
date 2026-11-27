package com.dadap.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;

/** 권한 규칙 = docs/overview.md §6. 세션 + 폼 로그인, 응답은 리다이렉트 없이 상태 코드로. */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            // ponytail: CSRF 끔(SameSite=Lax 세션 쿠키로 대체). 외부 도메인 폼이 생기면 CSRF 토큰 도입
            .csrf(c -> c.disable())
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/login").permitAll()
                .requestMatchers("/api/admin/knowledge/**").hasRole("ADMIN")
                .requestMatchers("/api/admin/**").hasRole("AGENT")
                .requestMatchers("/api/inquiries/**").hasRole("CUSTOMER")
                .requestMatchers("/api/**").authenticated()
                .anyRequest().permitAll())
            .formLogin(f -> f
                .loginProcessingUrl("/api/login")
                .successHandler((req, res, auth) -> MeController.write(res, auth))
                .failureHandler((req, res, e) -> res.sendError(HttpStatus.UNAUTHORIZED.value(), "아이디 또는 비밀번호가 틀렸습니다")))
            .logout(l -> l.logoutUrl("/api/logout").logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
            .exceptionHandling(e -> e.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    /** ADMIN은 AGENT 권한을 포함한다. */
    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_AGENT");
    }

    // ponytail: 시드 계정 3개를 메모리에 둔다. 회원가입이 생기면 DB 사용자 테이블로 교체
    @Bean
    UserDetailsService users(@Value("${dadap.seed-password}") String pw) {
        PasswordEncoder enc = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(
            User.withUsername("customer1").password(enc.encode(pw)).roles("CUSTOMER").build(),
            User.withUsername("agent1").password(enc.encode(pw)).roles("AGENT").build(),
            User.withUsername("admin1").password(enc.encode(pw)).roles("ADMIN").build());
    }
}
