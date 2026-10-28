package com.loopbase.kernel.briefing;

import com.fasterxml.jackson.databind.node.ObjectNode;

/** Protected snapshot seam; only test code supplies synthetic provenance. */
public interface SummarySource {
    record Snapshot(long actor,long tenant,String role,String kind,Long patientId,TextOrganizer.Origin origin,
                    ObjectNode facts,ObjectNode references,String sourceHash,String asOf,String day) { }
    Snapshot capture(long source,String kind,Long patientId);
    void finish(long source);
}
