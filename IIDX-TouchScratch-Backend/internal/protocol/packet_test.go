package protocol

import "testing"

func TestPhysicsConfigPacketRoundTrip(t *testing.T) {
	want := Packet{
		Type:             TypePhysicsConfig,
		SessionID:        1234,
		Sequence:         17,
		Friction:         4.5,
		StopThreshold:    0.075,
		VelocityWindowMS: 45,
		InputResetGapMS:  150,
	}

	got, err := Decode(Encode(want))
	if err != nil {
		t.Fatalf("Decode(Encode(config)) error = %v", err)
	}

	if got.Type != want.Type ||
		got.SessionID != want.SessionID ||
		got.Sequence != want.Sequence ||
		got.Friction != want.Friction ||
		got.StopThreshold != want.StopThreshold ||
		got.VelocityWindowMS != want.VelocityWindowMS ||
		got.InputResetGapMS != want.InputResetGapMS {
		t.Fatalf("config round trip = %+v, want %+v", got, want)
	}
}
