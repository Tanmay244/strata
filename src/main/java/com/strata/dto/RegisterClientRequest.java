package com.strata.dto;

/**
 * JSON body for {@code POST /clients}.
 *
 * @param name human-readable label for the registering program; required after trim, at most 100
 *     characters
 */
public record RegisterClientRequest(String name) {}
