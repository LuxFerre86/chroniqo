package com.luxferre.chroniqo.api.dto;

import jakarta.validation.constraints.NotNull;

/**
 * A selectable code/name pair, used for countries and their subdivisions.
 *
 * @param code ISO code
 * @param name display name
 */
public record LookupItem(@NotNull String code, @NotNull String name) {
}
