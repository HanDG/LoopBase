package com.loopbase.kernel.identity.port;

/** A business module can refuse merge without exposing its records to administrators. */
public interface IdentityMergeGuard {
    boolean hasBusinessData(long identityId);
}
