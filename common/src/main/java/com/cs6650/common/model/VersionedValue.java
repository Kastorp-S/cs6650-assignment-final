package com.cs6650.common.model;

/**
 * A value stored in the KV database along with its monotonically increasing version number.
 * The version is used by quorum reads to identify the most recent write.
 */
public class VersionedValue {

    private String value;
    private int version;

    public VersionedValue() {}

    public VersionedValue(String value, int version) {
        this.value = value;
        this.version = version;
    }

    public String getValue()  { return value; }
    public int getVersion()   { return version; }
    public void setValue(String value)   { this.value = value; }
    public void setVersion(int version) { this.version = version; }
}
