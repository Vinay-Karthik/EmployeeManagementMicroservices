package org.example.leave.repository;

import org.example.leave.entity.LeaveBalance;
import org.example.leave.entity.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, Long> {

    Optional<LeaveBalance> findByEmployeeIdAndLeaveTypeAndLeaveYear(Long employeeId, LeaveType leaveType, int leaveYear);

    List<LeaveBalance> findByEmployeeIdAndLeaveYearOrderByLeaveTypeAsc(Long employeeId, int leaveYear);

    void deleteByEmployeeId(Long employeeId);
}
