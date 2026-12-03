package physics

import (
	"math"
	"time"
)

type Input struct {
	Velocity float64
	Touching bool
}

type State struct {
	Position float64
	Velocity float64
	Touching bool
}

type Config struct {
	// Friction controls how quickly the platter slows after release.
	// Higher values mean stronger friction.
	Friction      float64
	StopThreshold float64
}

const (
	DefaultFriction      = 4.0
	MinFriction          = DefaultFriction / 3
	MaxFriction          = DefaultFriction * 3
	DefaultStopThreshold = 0.05
	MinStopThreshold     = DefaultStopThreshold / 3
	MaxStopThreshold     = DefaultStopThreshold * 3
)

type Scratch struct {
	config Config
	state  State
}

func DefaultConfig() Config {
	return Config{
		Friction:      DefaultFriction,
		StopThreshold: DefaultStopThreshold,
	}
}

func NormalizeConfig(config Config) Config {
	if math.IsNaN(config.Friction) || math.IsInf(config.Friction, 0) {
		config.Friction = DefaultFriction
	}
	config.Friction = math.Max(
		MinFriction,
		math.Min(MaxFriction, config.Friction),
	)

	if math.IsNaN(config.StopThreshold) ||
		math.IsInf(config.StopThreshold, 0) ||
		config.StopThreshold == 0 {
		config.StopThreshold = DefaultStopThreshold
	}
	config.StopThreshold = math.Max(
		MinStopThreshold,
		math.Min(MaxStopThreshold, config.StopThreshold),
	)

	return config
}

func NewScratch(config Config) *Scratch {
	scratch := &Scratch{}
	scratch.Configure(config)
	return scratch
}

func (s *Scratch) Configure(config Config) {
	s.config = NormalizeConfig(config)
}

func (s *Scratch) Update(input Input, dt time.Duration) State {
	if dt <= 0 {
		return s.state
	}

	deltaSeconds := dt.Seconds()

	if input.Touching {
		// Direct response while the user is controlling the platter.
		if !math.IsNaN(input.Velocity) &&
			!math.IsInf(input.Velocity, 0) {
			s.state.Velocity = input.Velocity
		}
	} else {
		// Exponential friction while the platter is released.
		s.state.Velocity *= math.Exp(
			-s.config.Friction * deltaSeconds,
		)

		// Stop insignificant residual movement.
		if math.Abs(s.state.Velocity) < s.config.StopThreshold {
			s.state.Velocity = 0
		}
	}

	s.state.Position += s.state.Velocity * deltaSeconds
	s.state.Touching = input.Touching

	return s.state
}

func (s *Scratch) Reset() {
	s.state = State{}
}

func (s *Scratch) State() State {
	return s.state
}
