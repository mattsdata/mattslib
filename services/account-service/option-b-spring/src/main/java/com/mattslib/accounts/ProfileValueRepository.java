package com.mattslib.accounts;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfileValueRepository extends JpaRepository<ProfileValue, Long> {
    List<ProfileValue> findByAccountIdAndAppId(UUID accountId, String appId);
    List<ProfileValue> findByAccountId(UUID accountId);
    Optional<ProfileValue> findByAccountIdAndAppIdAndFieldKey(UUID accountId, String appId, String fieldKey);
}
