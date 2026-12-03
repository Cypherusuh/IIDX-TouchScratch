package input

import (
	"testing"
	"time"
)

func TestNormalizeConfigBoundsAndOrdersResetGap(t *testing.T) {
	config := NormalizeConfig(Config{
		VelocityWindow: 2 * time.Millisecond,
		InputResetGap:  500 * time.Millisecond,
	})
	if config.VelocityWindow != MinVelocityWindow {
		t.Fatalf("velocity window = %s, want %s", config.VelocityWindow, MinVelocityWindow)
	}
	if config.InputResetGap != MaxInputResetGap {
		t.Fatalf("input reset gap = %s, want %s", config.InputResetGap, MaxInputResetGap)
	}

	config = NormalizeConfig(Config{
		VelocityWindow: MaxVelocityWindow,
		InputResetGap:  MinInputResetGap,
	})
	if config.InputResetGap != MaxVelocityWindow {
		t.Fatalf("input reset gap = %s, want at least velocity window %s", config.InputResetGap, MaxVelocityWindow)
	}
}
