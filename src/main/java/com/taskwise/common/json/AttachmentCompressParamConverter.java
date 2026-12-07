package com.taskwise.common.json;

import jakarta.persistence.Converter;

@Converter
public class AttachmentCompressParamConverter extends AbstractJsonAttributeConverter {
    public AttachmentCompressParamConverter() {
        super("ATTACHMENT_COMPRESS_PARAM");
    }
}
