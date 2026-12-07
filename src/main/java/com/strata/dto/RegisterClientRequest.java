package com.strata.dto;

/**
 * Body of {@code POST /clients}. AI-generated (Claude Code).
 *
 * @param name label for the registering client program; required, at most 100 characters
 */
public record RegisterClientRequest(String name) {}
