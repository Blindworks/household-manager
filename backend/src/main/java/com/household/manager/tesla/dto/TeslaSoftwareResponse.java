package com.household.manager.tesla.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.List;

/**
 * GET /v1/tesla/software — installed software version, a pending update and the recorded version
 * history, newest first. Times are local household time and poll times.
 *
 * @param currentVersion        installed version from the last poll, else the newest recorded one
 * @param currentSince          when the installed version was first seen, {@code null} if not recorded yet
 * @param currentSinceRecording {@code true} when {@code currentSince} is only the start of recording
 * @param updateVersion         pending update, {@code null} if none
 * @param updateStatus          state of the pending update as reported by Tesla ({@code available} …)
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TeslaSoftwareResponse(String currentVersion, LocalDateTime currentSince,
                                    Boolean currentSinceRecording, String updateVersion, String updateStatus,
                                    List<Version> versions) {

    /**
     * @param initial  already installed when recording started ({@code seenAt} is not the install date)
     * @param until    when the next version was first seen, {@code null} for the installed one
     * @param days     whole days the version was (or is) installed, counted from {@code seenAt}
     */
    public record Version(long id, String version, String previousVersion, LocalDateTime seenAt, boolean initial,
                          LocalDateTime until, long days) {
    }
}
