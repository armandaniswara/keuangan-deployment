package com.example.Keuangan.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "transaksi", indexes = {
	@Index(name = "idx_transaksi_user_id", columnList = "user_id"),
	@Index(name = "idx_transaksi_user_tanggal", columnList = "user_id, tanggal")
})
public class Transaksi {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false,
			foreignKey = @ForeignKey(name = "fk_transaksi_user"))
	@JsonIgnore
	private User user;

	@NotNull
	private LocalDate tanggal;

	@NotNull
	@Enumerated(EnumType.STRING)
	private JenisTransaksi jenis;

	private String kategori;

	@Column(name = "kategori_id")
	private Long kategoriId;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "kategori_id", insertable = false, updatable = false)
	@JsonIgnore
	private Kategori masterKategori;

	private String deskripsi;

	@NotNull
	@Positive
	private BigDecimal jumlah;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@Column(name = "updated_at")
	private LocalDateTime updatedAt;

	@PrePersist
	protected void onCreate() {
		createdAt = LocalDateTime.now();
		updatedAt = LocalDateTime.now();
	}

	@PreUpdate
	protected void onUpdate() {
		updatedAt = LocalDateTime.now();
	}
}
