package org.example.employeemanagement;

import org.example.employeemanagement.exception.ResourceNotFoundException;
import org.example.employeemanagement.service.DepartmentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class LoggingAspectIntegrationTest {

    @Autowired
    private DepartmentService departmentService;

    @Test
    void logsMethodEntryCompletionAndExceptions(CapturedOutput output) {
        departmentService.getAll(PageRequest.of(0, 5));

        assertTrue(output.getOut().contains("Entering DepartmentService.getAll(..)"));
        assertTrue(output.getOut().contains("Completed DepartmentService.getAll(..) in "));

        assertThrows(ResourceNotFoundException.class, () -> departmentService.getById(99999L));

        assertTrue(output.getOut().contains("Exception in DepartmentService.getById(..): ResourceNotFoundException"));
    }
}
