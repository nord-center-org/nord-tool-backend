package br.com.nord_tool_backend.domain;

import java.io.Serial;
import java.io.Serializable;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@SuperBuilder(toBuilder = true)
public abstract class GlobalDomain implements Serializable{

    @Serial
    private static final long serialVersionUID = -1241232446441658L;

    private Long id;

    public GlobalDomain() {
    }

}
