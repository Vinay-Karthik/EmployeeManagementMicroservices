package org.example.employeemanagement.security;

import jakarta.servlet.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@Slf4j
public class RequestLoggingFilter implements Filter {

   @Override
   public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {

      long start = System.currentTimeMillis();

      log.info("Request started");
      try {
         chain.doFilter(request, response);
      } finally {
         long end = System.currentTimeMillis();

         log.info("Execution time: " + (end - start) + " ms");
      }
   }
}
