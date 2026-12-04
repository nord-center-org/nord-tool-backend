package br.com.nord_tool_backend.service.marketing;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;

/** Leitura limitada ao cabeçalho ISO BMFF. Rejeita MP4 fragmentado sem duração conhecida. */
public final class DuracaoMp4 {
    private static final int MOOV = 0x6d6f6f76;
    private static final int MVHD = 0x6d766864;
    private static final int FTYP = 0x66747970;

    private DuracaoMp4() { }

    public static double segundos(Path caminho) throws IOException {
        try (RandomAccessFile f = new RandomAccessFile(caminho.toFile(), "r")) {
            if (f.length() < 16) throw new IOException("Cabeçalho MP4 incompleto.");
            f.readInt();
            if (f.readInt() != FTYP) throw new IOException("Arquivo sem cabeçalho MP4.");
            return buscar(f, 0, f.length(), false);
        }
    }

    private static double buscar(RandomAccessFile f, long cursor, long limite, boolean dentro) throws IOException {
        for (int i = 0; i < 2000 && cursor <= limite - 8; i++) {
            f.seek(cursor);
            long n = Integer.toUnsignedLong(f.readInt());
            int tipo = f.readInt();
            int cab = 8;
            if (n == 1 && cursor <= limite - 16) {
                n = f.readLong();
                cab = 16;
            } else if (n == 0) {
                n = limite - cursor;
            }
            if (n < cab || n > limite - cursor) break;
            if (!dentro && tipo == MOOV) return buscar(f, cursor + cab, cursor + n, true);
            if (dentro && tipo == MVHD && n >= cab + 20) {
                int v = f.readUnsignedByte();
                if (v != 0 && v != 1 || v == 1 && n < cab + 32) break;
                f.skipBytes(v == 0 ? 11 : 19);
                long escala = Integer.toUnsignedLong(f.readInt());
                long duracao = v == 0 ? Integer.toUnsignedLong(f.readInt()) : f.readLong();
                if (escala > 0 && duracao > 0 && (v == 1 || duracao != 0xFFFFFFFFL)) {
                    return (double) duracao / escala;
                }
                break;
            }
            cursor += n;
        }
        throw new IOException("Não consegui determinar a duração do MP4.");
    }
}
