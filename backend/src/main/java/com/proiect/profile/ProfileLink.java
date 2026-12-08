package com.proiect.profile;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class ProfileLink {

    @Column(name = "label", nullable = false, length = 150)
    public String label;

    @Column(name = "url", nullable = false, length = 500)
    public String url;

    public ProfileLink() {
    }

    public ProfileLink(String label, String url) {
        this.label = label;
        this.url = url;
    }
}
