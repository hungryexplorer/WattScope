package org.wattscope.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

@Component
public class LocalAccess extends OncePerRequestFilter {
    private final Set<String> hosts, origins;
    private final ObjectMapper json;
    public LocalAccess(@Value("${wattscope.allowed-hosts}") String hosts,
                       @Value("${wattscope.allowed-origins}") String origins, ObjectMapper json) {
        this.hosts = list(hosts.toLowerCase(Locale.ROOT));
        this.origins = list(origins);
        this.json = json;
    }
    private static Set<String> list(String csv) {
        return Arrays.stream(csv.split(",")).map(String::strip).filter(s -> !s.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }
    private static String single(HttpServletRequest request, String name) {
        var values = Collections.list(request.getHeaders(name));
        return values.size() == 1 ? values.getFirst() : "";
    }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        long started = System.nanoTime();
        req.setAttribute("requestId",requestId);
        res.setHeader("X-Request-Id",requestId);
        res.setHeader("X-Content-Type-Options","nosniff");
        boolean write = !Set.of("GET","HEAD","OPTIONS").contains(req.getMethod());
        boolean badOrigin = req.getHeader("Origin") != null && !origins.contains(single(req,"Origin"));
        if (!hosts.contains(single(req,"Host").toLowerCase(Locale.ROOT)) || badOrigin
                || (write && !"1".equals(single(req,"X-WattScope-Request")))) {
            res.setStatus(403);
            res.setContentType("application/problem+json");
            json.writeValue(res.getOutputStream(),new Failure(403,"REQUEST_REJECTED","Request failed the local access check.").body(requestId));
            return;
        }
        try {
            chain.doFilter(req,res);
        } finally {
            if (req.getRequestURI().startsWith("/api/"))
                org.slf4j.LoggerFactory.getLogger(LocalAccess.class).info("requestId={} method={} route={} status={} durationMs={} inserted={} skipped={}",
                    requestId,req.getMethod(),req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),res.getStatus(),
                    (System.nanoTime()-started)/1_000_000,req.getAttribute("inserted"),req.getAttribute("skipped"));
        }
    }
}
