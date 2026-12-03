package com.proiect.pro;

import java.time.LocalDate;

public record CreateProjectRequest(
    String title,
    String category,
    String description,
    String icon,
    LocalDate dueDate,
    Boolean dueSoon
) {
}
