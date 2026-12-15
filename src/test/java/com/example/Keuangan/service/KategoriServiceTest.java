package com.example.Keuangan.service;

import com.example.Keuangan.entity.Kategori;
import com.example.Keuangan.repository.KategoriRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static com.example.Keuangan.entity.JenisTransaksi.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class KategoriServiceTest {
    private final KategoriRepository repository = mock(KategoriRepository.class);
    private final KategoriService service = new KategoriService(repository);

    @Test
    void rejectMissingUnknownAndWrongType() {
        assertThatIllegalArgumentException().isThrownBy(() -> service.resolve(null, " ", PEMASUKAN, null));
        assertThatIllegalArgumentException().isThrownBy(() -> service.resolve(80L, null, PEMASUKAN, null));
        Kategori k = mock(Kategori.class);
        when(k.getJenis()).thenReturn(PEMASUKAN);
        when(k.isAktif()).thenReturn(true);
        when(repository.findById(1L)).thenReturn(Optional.of(k));
        assertThatIllegalArgumentException().isThrownBy(() -> service.resolve(1L, null, PENGELUARAN, null));
        assertThat(service.resolve(1L, null, PEMASUKAN, null)).isSameAs(k);
    }

    @Test
    void inactiveOnlyAllowedWhenRetainedOnExistingTransaction() {
        Kategori k = mock(Kategori.class);
        when(k.getJenis()).thenReturn(PENGELUARAN);
        when(k.getId()).thenReturn(7L);
        when(repository.findById(7L)).thenReturn(Optional.of(k));
        assertThat(service.detail(7L)).isEmpty();
        assertThatIllegalArgumentException().isThrownBy(() -> service.resolve(7L, null, PENGELUARAN, null));
        assertThatIllegalArgumentException().isThrownBy(() -> service.resolve(7L, null, PENGELUARAN, 4L));
        assertThat(service.resolve(7L, null, PENGELUARAN, 7L)).isSameAs(k);
    }
}
