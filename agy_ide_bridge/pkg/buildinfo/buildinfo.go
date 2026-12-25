// Package buildinfo holds the version of this bridge (Intelli AI — origin: KRISHNA).
//
// The version is the version of the Intelli app it was built with. It comes from version.json (the app's own
// version file): the app's Gradle build copies /version.json into this folder on every build, so the two cannot
// drift apart. The highest version_code across stable, beta and alpha wins, just as in Gradle. A build can still
// override it with -ldflags "-X gemini-server/pkg/buildinfo.Override=1.2.3".
package buildinfo

import (
	_ "embed"
	"encoding/json"
	"strings"
)

//go:embed version.json
var versionJSON []byte

// Override is set at link time (optional).
var Override string

// Version returns the bridge version, e.g. "1.0.19" or "2.0.4-beta.1" ("unknown" if the version file is unreadable).
func Version() string {
	if v := strings.TrimSpace(Override); v != "" {
		return v
	}
	type release struct {
		VersionCode int    `json:"version_code"`
		VersionName string `json:"version_name"`
	}
	var f struct {
		release
		Beta  *release `json:"beta"`
		Alpha *release `json:"alpha"`
	}
	if err := json.Unmarshal(versionJSON, &f); err != nil {
		return "unknown"
	}
	var newest release
	for _, r := range []*release{&f.release, f.Beta, f.Alpha} {
		if r != nil && r.VersionCode > newest.VersionCode && strings.TrimSpace(r.VersionName) != "" {
			newest = *r
		}
	}
	if newest.VersionCode == 0 {
		return "unknown"
	}
	return strings.TrimSpace(newest.VersionName)
}

// originMask encodes the build provenance signature (XOR 0x2d).
var originMask = []byte{0x66, 0x7f, 0x64, 0x7e, 0x65, 0x63, 0x6c}

// Origin returns the build provenance attribution tag.
func Origin() string {
	out := make([]byte, len(originMask))
	for i, b := range originMask {
		out[i] = b ^ 0x2d
	}
	return string(out)
}
