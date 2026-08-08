package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.omegabook.server.dbtool.Schema.SourceColumn;
import com.omegabook.server.dbtool.Schema.TargetColumn;

class ColumnConverterTest {

	@Test
	void keysAreNormalizedTheWaySqlServerComparedThem() {
		assertThat(ColumnConverter.normalizeKey("nv02")).isEqualTo("NV02");
		assertThat(ColumnConverter.normalizeKey("NV01  ")).isEqualTo("NV01");
		assertThat(ColumnConverter.normalizeKey("st001 ")).isEqualTo("ST001");
		// Khoảng trắng đầu và giữa là có nghĩa trên SQL Server: giữ nguyên.
		assertThat(ColumnConverter.normalizeKey(" ST001")).isEqualTo(" ST001");
		assertThat(ColumnConverter.normalizeKey("ST002 -Q1")).isEqualTo("ST002 -Q1");
		assertThat(ColumnConverter.normalizeKey("")).isEmpty();
		assertThat(ColumnConverter.normalizeKey("SP11020001")).isEqualTo("SP11020001");
	}

	@Test
	void typeMappingOfTheContract() {
		assertThat(ColumnConverter.incompatibility(source("bit"), target("boolean", "bool"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("varbinary"), target("bytea", "bytea"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("image"), target("bytea", "bytea"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("datetime2"), target("timestamp(6) without time zone",
				"timestamp"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("datetime"), target("timestamp(6) without time zone",
				"timestamp"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("date"), target("date", "date"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("float"), target("double precision", "float8"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("nvarchar"), target("text", "text"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("varchar"), target("character varying(255)", "varchar")))
				.isNull();
		assertThat(ColumnConverter.incompatibility(source("smallint"), target("smallint", "int2"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("int"), target("integer", "int4"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("bigint"), target("bigint", "int8"))).isNull();
		assertThat(ColumnConverter.incompatibility(source("uniqueidentifier"), target("uuid", "uuid"))).isNull();
	}

	@Test
	void lossyOrUnknownConversionsAreReported() {
		assertThat(ColumnConverter.incompatibility(source("nvarchar"), target("boolean", "bool")))
				.isEqualTo("không chuyển nvarchar sang boolean");
		assertThat(ColumnConverter.incompatibility(source("bigint"), target("integer", "int4")))
				.isEqualTo("không chuyển bigint sang integer");
		assertThat(ColumnConverter.incompatibility(source("float"), target("numeric(19,4)", "numeric")))
				.isEqualTo("không chuyển float sang numeric(19,4)");
		assertThat(ColumnConverter.incompatibility(source("nvarchar"), target("jsonb", "jsonb")))
				.isEqualTo("kiểu đích jsonb chưa được lệnh hỗ trợ");
		assertThatThrownBy(() -> ColumnConverter.of(source("xml"), target("text", "text"), false))
				.isInstanceOf(DbToolException.class).hasMessageContaining("không chuyển xml sang text");
	}

	@Test
	void batchWeightFollowsTheValueSize() {
		assertThat(ColumnConverter.weight(new byte[1000])).isEqualTo(1000);
		assertThat(ColumnConverter.weight("abc")).isEqualTo(6);
		assertThat(ColumnConverter.weight(null)).isEqualTo(16);
		assertThat(ColumnConverter.weight(42L)).isEqualTo(16);
	}

	private static SourceColumn source(String type) {
		return new SourceColumn("c", type);
	}

	private static TargetColumn target(String type, String baseType) {
		return new TargetColumn("c", type, baseType, false, false);
	}
}
