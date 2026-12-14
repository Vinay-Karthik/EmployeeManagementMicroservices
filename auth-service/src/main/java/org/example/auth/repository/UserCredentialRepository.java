package org.example.auth.repository;

import org.example.auth.entity.UserCredential;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserCredentialRepository extends JpaRepository<UserCredential, Long> {

    Optional<UserCredential> findByUsername(String username);

    Optional<UserCredential> findByKeycloakId(String keycloakId);

    Optional<UserCredential> findBySubjectId(Long subjectId);

    boolean existsByUsername(String username);

    boolean existsByUsernameIgnoreCaseAndSubjectIdNot(String username, Long subjectId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndSubjectIdNot(String email, Long subjectId);

    void deleteBySubjectId(Long subjectId);
}
