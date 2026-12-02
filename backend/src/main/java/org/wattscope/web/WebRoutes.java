package org.wattscope.web;

import java.util.*;
import jakarta.servlet.http.*;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@Configuration
public class WebRoutes implements WebMvcConfigurer {
    @Override public void addViewControllers(ViewControllerRegistry registry) {
        for (String path : List.of("/meters","/data","/history","/costs"))
            registry.addViewController(path).setViewName("forward:/index.html");
    }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override public boolean preHandle(HttpServletRequest request,HttpServletResponse response,Object handler) {
                if (request.getQueryString() == null) return true;
                String template = String.valueOf(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
                Set<String> allowed = request.getMethod().equals("GET") ? switch(template) {
                    case "/api/v1/meters","/api/v1/meters/{m}/devices" -> Set.of("page","size","includeArchived");
                    case "/api/v1/tariffs" -> Set.of("page","size");
                    case "/api/v1/meters/{m}/summary","/api/v1/meters/{m}/export.csv" -> Set.of("from","to");
                    case "/api/v1/meters/{m}/cost" -> Set.of("from","to","tariffId");
                    case "/api/v1/meters/{m}/series" -> Set.of("from","to","bucket");
                    default -> Set.of();
                } : Set.of();
                request.getParameterMap().forEach((name,values) -> {
                    if (!allowed.contains(name) || values.length != 1) throw Input.bad(name);
                });
                return true;
            }
        }).addPathPatterns("/api/v1/**");
    }

    @RestController
    static class Health {
        private final JdbcTemplate jdbc;
        Health(JdbcTemplate jdbc) { this.jdbc = jdbc; }
        @GetMapping("/health/ready") public ResponseEntity<?> ready() {
            try {
                jdbc.queryForObject("SELECT 1",Integer.class);
                return ResponseEntity.ok(Map.of("status","UP"));
            } catch (DataAccessException unavailable) {
                return ResponseEntity.status(503).body(Map.of("status","DOWN"));
            }
        }
    }
}
