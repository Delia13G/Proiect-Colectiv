package com.proiect.pro;

import java.time.LocalDate;

public record UpdateProjectRequest(
    String title,
    String category,
    String description,
    String icon,
    Integer progress,
    LocalDate dueDate,
    Boolean dueSoon
) {
}
