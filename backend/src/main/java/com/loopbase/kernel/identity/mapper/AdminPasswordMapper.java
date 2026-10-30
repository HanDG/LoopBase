package com.loopbase.kernel.identity.mapper;

import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.*;

public interface AdminPasswordMapper {
    record PasswordRow(Long identityId, String passwordHash, boolean mustChange,
                       int failedAttempts, OffsetDateTime lockedUntil) { }

    @Select("SELECT identity_id,password_hash,must_change,failed_attempts,locked_until FROM platform_admin_password WHERE username='admin'")
    PasswordRow find();

    @Select("SELECT identity_id,password_hash,must_change,failed_attempts,locked_until FROM platform_admin_password WHERE username='admin' FOR UPDATE")
    PasswordRow lock();

    @Insert("INSERT INTO platform_admin_password(username,identity_id,password_hash) VALUES('admin',#{identityId},#{hash}) ON CONFLICT DO NOTHING")
    int provision(@Param("identityId") long identityId, @Param("hash") String hash);

    @Update("UPDATE platform_admin_password SET failed_attempts=#{failures},locked_until=#{until},updated_at=now() WHERE username='admin'")
    int attempts(@Param("failures") int failures, @Param("until") OffsetDateTime until);

    @Update("UPDATE platform_admin_password SET password_hash=#{hash},must_change=false,failed_attempts=0,locked_until=NULL,updated_at=now() WHERE username='admin' AND must_change=true")
    int activate(@Param("hash") String hash);

    @Update("UPDATE platform_admin_password SET password_hash=#{hash},failed_attempts=0,locked_until=NULL,updated_at=clock_timestamp() WHERE username='admin' AND must_change=false")
    int change(@Param("hash") String hash);
}
