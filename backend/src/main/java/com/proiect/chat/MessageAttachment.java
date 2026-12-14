package com.proiect.chat;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "message_attachments")
public class MessageAttachment extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false)
    public Message message;

    @Column(name = "media_asset_id", length = 36)
    public String mediaAssetId;

    @Column(name = "url", nullable = false, length = 500)
    public String url;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    public ChatAttachmentKind kind = ChatAttachmentKind.FILE;

    @Column(name = "file_name", length = 255)
    public String fileName;

    @Column(name = "file_size")
    public Long fileSize;

    @Column(name = "mime_type", length = 150)
    public String mimeType;

    @Column(name = "width")
    public Integer width;

    @Column(name = "height")
    public Integer height;

    @Column(name = "sort_order", nullable = false)
    public int sortOrder = 0;
}