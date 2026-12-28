package com.test.testusemodelstructureoutput.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

public record Animal(@JsonProperty(required = true, value = "animal_name") @JsonPropertyDescription("此字段是动物的名称") String name,
                     Integer age) {
}
