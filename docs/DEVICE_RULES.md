# Device ownership

`TelemetryModule` owns sampling, counter deltas and measurement conversions. Raw byte fields remain available to tool callers; the monitor reads derived display values. Missing CPU data is reported as unavailable, not a fabricated sample. Android restrictions can prevent a measurement.

`DeviceTools` owns USB enumeration and transfers for the agent. Android asks the user for permission per device; a denied request is reported, not retried silently.

The monitor can pause live samples without disabling the module. It does not present a sensor chooser when there are no sensors to select.

The standard workspace shows Android sensor, battery and memory readings without probing the ADB helper. Only sample `/proc/stat` through the ADB broker when CPU details are requested. Local mode never starts a privileged broker for telemetry. Screen capture and UI inspection require the explicit ADB mode; USB uses Android’s own permission flow in either mode.
