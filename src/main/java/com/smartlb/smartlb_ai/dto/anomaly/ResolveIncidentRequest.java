package com.smartlb.smartlb_ai.dto.anomaly;

public record ResolveIncidentRequest(
    String notes,
    String resolutionNotes
) {
    public ResolveIncidentRequest(String notes) {
        this(notes, notes);
    }
}
