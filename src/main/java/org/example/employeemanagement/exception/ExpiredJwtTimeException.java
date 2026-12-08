package org.example.employeemanagement.exception;

public class ExpiredJwtTimeException extends RuntimeException {

   public ExpiredJwtTimeException(String message) {
      super(message);
   }
}
