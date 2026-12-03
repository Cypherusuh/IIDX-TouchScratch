package input

import "time"

const (
	DefaultVelocityWindow = 30 * time.Millisecond
	MinVelocityWindow     = 10 * time.Millisecond
	MaxVelocityWindow     = 90 * time.Millisecond
	DefaultInputResetGap  = 100 * time.Millisecond
	MinInputResetGap      = 34 * time.Millisecond
	MaxInputResetGap      = 300 * time.Millisecond
)

type Config struct {
	VelocityWindow time.Duration
	InputResetGap  time.Duration
}

type Processor struct {
	velocity *VelocityCalculator
}

func NewProcessor() *Processor {
	return NewProcessorWithConfig(DefaultConfig())
}

func DefaultConfig() Config {
	return Config{
		VelocityWindow: DefaultVelocityWindow,
		InputResetGap:  DefaultInputResetGap,
	}
}

func NormalizeConfig(config Config) Config {
	if config.VelocityWindow < MinVelocityWindow {
		config.VelocityWindow = MinVelocityWindow
	} else if config.VelocityWindow > MaxVelocityWindow {
		config.VelocityWindow = MaxVelocityWindow
	}

	if config.InputResetGap < MinInputResetGap {
		config.InputResetGap = MinInputResetGap
	} else if config.InputResetGap > MaxInputResetGap {
		config.InputResetGap = MaxInputResetGap
	}

	if config.InputResetGap < config.VelocityWindow {
		config.InputResetGap = config.VelocityWindow
	}

	return config
}

func NewProcessorWithConfig(config Config) *Processor {
	processor := &Processor{}
	processor.Configure(config)
	return processor
}

func (p *Processor) Configure(config Config) {
	config = NormalizeConfig(config)
	p.velocity = NewVelocityCalculator(
		config.VelocityWindow,
		config.InputResetGap,
	)
}

func (p *Processor) Process(sample Sample) ProcessedSample {
	velocity := p.velocity.Add(sample)

	return ProcessedSample{
		DeltaAngle:    sample.DeltaAngle,
		AverageRadius: sample.AverageRadius,
		TouchAngle:    sample.TouchAngle,
		Timestamp:     sample.Timestamp,
		FingerCount:   sample.FingerCount,
		Velocity:      velocity,
	}
}

func (p *Processor) Reset() {
	p.velocity.Reset()
}
