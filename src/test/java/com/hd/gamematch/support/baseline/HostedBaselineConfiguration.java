package com.hd.gamematch.support.baseline;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;
import javax.sql.DataSource;
import java.io.IOException;

@TestConfiguration(proxyBeanMethods = false)
public class HostedBaselineConfiguration {
    // static 등록으로 DataSource 초기화 전에 측정기를 연결한다.
    @Bean
    static MetricsPostProcessor baselineMetricsPostProcessor() { return new MetricsPostProcessor(); }

    @Bean
    JdbcRequestMetrics jdbcRequestMetrics(MetricsPostProcessor processor) { return processor.metrics; }

    @Bean
    FilterRegistrationBean<OncePerRequestFilter> baselineRequestFilter(JdbcRequestMetrics metrics) {
        FilterRegistrationBean<OncePerRequestFilter> registration = new FilterRegistrationBean<>();
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        registration.setFilter(new OncePerRequestFilter() {
            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                    throws ServletException, IOException {
                String id = request.getHeader("X-Baseline-Id");
                if (!"GET".equals(request.getMethod()) || !"/friendly-matches/hosted".equals(request.getRequestURI())
                        || id == null) {
                    chain.doFilter(request, response);
                    return;
                }
                ContentCachingResponseWrapper buffered = new ContentCachingResponseWrapper(response);
                metrics.begin();
                long start = System.nanoTime();
                try {
                    chain.doFilter(request, buffered);
                    // 전체 응답을 클라이언트에 전달하기 전에 측정 결과를 확정한다.
                    metrics.finish(id, System.nanoTime() - start);
                } finally {
                    metrics.clear();
                    buffered.copyBodyToResponse();
                }
            }
        });
        return registration;
    }

    static final class MetricsPostProcessor implements BeanPostProcessor {
        private final JdbcRequestMetrics metrics = new JdbcRequestMetrics();
        @Override
        public Object postProcessAfterInitialization(Object bean, String name) {
            return bean instanceof DataSource source ? metrics.wrap(source) : bean;
        }
    }
}
