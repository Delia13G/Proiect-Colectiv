package com.proiect.profile;

public record ProfileLinkDto(String label, String url) {
    public static ProfileLinkDto from(ProfileLink link) {
        return new ProfileLinkDto(link.label, link.url);
    }
}
