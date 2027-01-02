#include <stddef.h>
#include <stdint.h>

typedef struct {
    int8_t tag;
    int32_t value;
} Inner;

#pragma pack(push, 1)
typedef struct {
    int8_t flag;
    int32_t number;
    double decimal;
    int32_t values[2];
    Inner inner;
} PackedRecord;
#pragma pack(pop)

typedef union {
    int32_t number;
    int8_t bytes[5];
} PaddedUnion;

typedef struct {
    PaddedUnion values[2];
} UnionPair;

int64_t packed_record_size(void) {
    return sizeof(PackedRecord);
}

int64_t packed_record_inner_offset(void) {
    return offsetof(PackedRecord, inner);
}

double packed_record_sum(const PackedRecord* value) {
    Inner inner = value->inner;

    return value->flag + value->number + value->decimal
         + value->values[0] + value->values[1]
         + inner.tag + inner.value;
}

int64_t padded_union_size(void) {
    return sizeof(PaddedUnion);
}

int32_t union_pair_second(const UnionPair* value) {
    return value->values[1].number;
}

/* Upcall failure fixtures: each calls back and reports what native code observed. */

int32_t call_enum(int32_t (*callback)(int32_t), int32_t value) {
    return callback(value);
}

typedef struct {
    void* context;
    int32_t (*flag)(void*);
    uint16_t (*letter)(void*);
    const char* (*text)(void*);
    int32_t (*mode)(void*);
} FailingTable;

int32_t failing_table_is_zeroed(const FailingTable* table) {
    return table->flag(table->context) == 0
        && table->letter(table->context) == 0
        && table->text(table->context) == NULL
        && table->mode(table->context) == 0;
}
