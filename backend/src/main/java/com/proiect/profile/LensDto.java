package com.proiect.profile;

import com.proiect.common.LensType;

public record LensDto(
    Long id,
    Long profileId,
    LensType lensType,
    String name,
    boolean active
) {
    public static LensDto from(Lens lens) {
        return new LensDto(
            lens.id,
            lens.profile.id,
            lens.lensType,
            lens.name,
            lens.active
        );
    }
}
