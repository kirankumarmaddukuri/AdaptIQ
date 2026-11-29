package com.adaptivelearning.repository;

import com.adaptivelearning.model.LearningPath;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LearningPathRepository extends MongoRepository<LearningPath, String> {
    List<LearningPath> findAllByUserId(String userId);
    List<LearningPath> findAllByUserIdOrderByGeneratedAtDesc(String userId);
    Optional<LearningPath> findFirstByUserIdAndRoleIdOrderByGeneratedAtDesc(String userId, String roleId);
}
