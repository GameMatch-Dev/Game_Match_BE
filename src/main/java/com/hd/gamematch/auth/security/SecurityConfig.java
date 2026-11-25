package com.hd.gamematch.auth.security;

import com.hd.gamematch.auth.config.AuthLoginProperties;
import com.hd.gamematch.auth.config.AuthCorsProperties;
import com.hd.gamematch.auth.config.JwtProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties({AuthLoginProperties.class, AuthCorsProperties.class, JwtProperties.class})
public class SecurityConfig {

    private final RestAuthenticationEntryPoint restAuthenticationEntryPoint;
    private final KakaoOAuth2LoginSuccessHandler kakaoOAuth2LoginSuccessHandler;
    private final KakaoOAuth2LoginFailureHandler kakaoOAuth2LoginFailureHandler;

    @Bean
    JwtDecoder jwtDecoder(JwtTokenService jwtTokenService) {
        return jwtTokenService.jwtDecoder();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AuthCorsProperties corsProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.origins());
        configuration.setAllowedMethods(List.of(
                HttpMethod.GET.name(),
                HttpMethod.POST.name(),
                // 호스트 로스터 PUT 요청의 CORS preflight를 허용한다.
                HttpMethod.PUT.name(),
                HttpMethod.PATCH.name(),
                HttpMethod.OPTIONS.name()
        ));
        configuration.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        // Bearer JWT를 헤더로 보내므로 쿠키 credential과 wildcard origin을 함께 허용하지 않는다.
        configuration.setAllowCredentials(false);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtDecoder jwtDecoder,
            CorsConfigurationSource corsConfigurationSource,
            ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider
    ) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                // OAuth2 state를 callback까지 보관할 때만 HttpSession을 잠시 사용한다.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .exceptionHandling(exception -> exception.authenticationEntryPoint(restAuthenticationEntryPoint))
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(HttpMethod.GET, "/auth/kakao/authorize", "/auth/kakao/callback").permitAll()
                        .requestMatchers("/oauth2/authorization/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/token").permitAll()
                        // 기존 게임 조회 계약은 이번 최소 인증 작업에서도 공개 API로 유지한다.
                        .requestMatchers(HttpMethod.GET, "/games", "/games/**").permitAll()
                        // 주최 경기 목록은 지정한 게임 프로필의 공개 요약만 제공한다.
                        .requestMatchers(HttpMethod.GET, "/friendly-matches/hosted").permitAll()
                        // 검색은 사용자 인증이 필요하다. 아래 공개 상세 조회 패턴보다 먼저 둬야 한다.
                        .requestMatchers(HttpMethod.GET, "/game-users/search").authenticated()
                        // 게임 프로필 상세는 공개 정보만 반환하므로 토큰 없이 조회할 수 있다.
                        // POST /game-users는 이 규칙에 해당하지 않아 계속 인증이 필요하다.
                        .requestMatchers(HttpMethod.GET, "/game-users/*").permitAll()
                        .anyRequest().authenticated()
                )
                // Bearer 추출과 JWT 인증 정보 저장은 Spring Security 기본 필터가 처리한다.
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.decoder(jwtDecoder))
                        .authenticationEntryPoint(restAuthenticationEntryPoint));

        // Kakao 환경 변수가 있는 실행 환경에서만 OAuth2 Client 필터를 구성한다.
        if (clientRegistrationRepositoryProvider.getIfAvailable() != null) {
            http.oauth2Login(oauth2 -> oauth2
                    .redirectionEndpoint(endpoint -> endpoint.baseUri("/auth/kakao/callback"))
                    .successHandler(kakaoOAuth2LoginSuccessHandler)
                    .failureHandler(kakaoOAuth2LoginFailureHandler)
            );
        }
        return http.build();
    }
}
