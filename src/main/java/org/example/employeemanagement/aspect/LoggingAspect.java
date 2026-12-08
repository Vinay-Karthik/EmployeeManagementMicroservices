package org.example.employeemanagement.aspect;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterThrowing;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Slf4j
public class LoggingAspect {

   // any return type , classpath, any subpackage, any method name, any arguments
   @Pointcut("execution(* org.example.employeemanagement.service..*(..))")
   public void serviceLayer() {
   }

   @Around("serviceLayer()")
   public Object logExecution(ProceedingJoinPoint joinPoint) throws Throwable {
      String method = joinPoint.getSignature().toShortString();
      log.info("Entering {}", method);

      long startMs = System.currentTimeMillis();
      Object result = joinPoint.proceed();
      long elapsedMs = System.currentTimeMillis() - startMs;

      log.info("Completed {} in {} ms", method, elapsedMs);
      return result;
   }

   @AfterThrowing(pointcut = "serviceLayer()", throwing = "ex")
   public void logException(JoinPoint joinPoint, Throwable ex) {
      log.error("Exception in {}: {}",
              joinPoint.getSignature().toShortString(),
              ex.getClass().getSimpleName());
   }
}
