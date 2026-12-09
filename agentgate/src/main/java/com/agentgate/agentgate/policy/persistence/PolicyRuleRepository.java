package com.agentgate.agentgate.policy.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PolicyRuleRepository
        extends JpaRepository<PolicyRuleEntity, Long> {

    List<PolicyRuleEntity> findByPolicyVersionOrderByIdAsc(
            Long policyVersion);
}
