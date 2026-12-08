package ma.ensa.smartcampus.dto;

import java.util.List;

/** Une page de résultats de recherche. */
public record ObjetPage(List<ObjetSummary> items, int page, int pages, long total) {}
