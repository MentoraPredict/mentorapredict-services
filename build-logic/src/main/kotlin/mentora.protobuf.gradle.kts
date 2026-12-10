// Convention that makes the Protobuf code generator available to shared contract libraries.
// The version is pinned in the catalog and injected by build-logic, so subprojects never repeat it.
plugins {
    id("com.google.protobuf")
}
