ALTER TABLE usuario
    ADD COLUMN senha_hash VARCHAR(255),
    ADD COLUMN ativo BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE usuario
    DROP CONSTRAINT usuario_tipo_check,
    ADD CONSTRAINT usuario_tipo_check CHECK (tipo IN ('SOLICITANTE', 'TECNICO', 'ADMIN'));
