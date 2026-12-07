package com.taskwise.common.json;

import jakarta.persistence.Converter;

@Converter
public class OperationDetailConverter extends AbstractJsonAttributeConverter {
    public OperationDetailConverter() {
        super("OPERATION_DETAIL");
    }
}
