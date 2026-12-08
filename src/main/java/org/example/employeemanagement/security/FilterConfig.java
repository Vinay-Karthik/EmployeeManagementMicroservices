package org.example.employeemanagement.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FilterConfig {

   @Bean
   public FilterRegistrationBean<BasicFilter> basicFilter() {

      FilterRegistrationBean<BasicFilter> registration =
              new FilterRegistrationBean<>();

      registration.setFilter(new BasicFilter());
//      registration.setEnabled(false);
      registration.addUrlPatterns("/*");

      return registration;
   }
}
