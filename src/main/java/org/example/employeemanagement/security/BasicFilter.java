package org.example.employeemanagement.security;

import jakarta.servlet.*;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.util.logging.Logger;

@Slf4j
public class BasicFilter implements Filter {

   @Override
   public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
      log.info("BasicFilter invoked");
      chain.doFilter(request, response);
   }
}
