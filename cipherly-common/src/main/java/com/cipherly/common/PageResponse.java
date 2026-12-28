package com.cipherly.common;

import java.util.List;

/** One page of results. Our own type, so the API does not depend on Spring's Page class. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
}
