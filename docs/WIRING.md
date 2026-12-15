# KuttyBot wiring

## Power path

```
18650 x2 (2S) --> 2S BMS (B-, BM, B+) --> P+ / P-
                                           |
     2S USB-C charger (8.4 V, left port) --+   (charges even when the switch is off)
                                           |
                       P+ --> KCD11 rocker switch --> SWITCHED +
                                                        |-- DRV8833 VM
                                                        |-- Mini-360 IN+  (set to 5.0 V BEFORE connecting!)
                                                        |-- 220 uF / 16 V cap (+)
                                                        '-- 100k --+-- GPIO3 (battery sense)
                                                                   '-- 33k -- GND
       Mini-360 OUT+ (5.0 V) --> ESP32-C3 "5V" pin
       ESP32-C3 "3V3" -------> MPU6050 VCC
       All GND / P- joined together (star point near the rocker switch)
```

- **Cells:** put them in opposite directions (+ up / - up). The series jumper then runs at the bottom, under the cells. BM (the middle tap) is that jumper.
- **Your "470" DC-DC module:** first set it to 5 V and check it with a multimeter. If it cannot go down to 5 V, it is a boost module, so do not use it. Use the Mini-360 instead.
- **Programming:** while the ESP32 is plugged into a computer over USB, turn the rocker switch OFF.

## Signals

| From | To | Notes |
|---|---|---|
| ESP32 GPIO5 | DRV8833 AIN1 | left motor |
| ESP32 GPIO6 | DRV8833 AIN2 | left motor |
| ESP32 GPIO7 | DRV8833 BIN1 | right motor |
| ESP32 GPIO10 | DRV8833 BIN2 | right motor |
| DRV8833 AOUT1/AOUT2 | left TT motor | |
| DRV8833 BOUT1/BOUT2 | right TT motor | |
| DRV8833 EEP / nSLEEP (if your board has it) | 3V3 | enables the driver |
| ESP32 GPIO8 | MPU6050 SDA | |
| ESP32 GPIO9 | MPU6050 SCL | |
| ESP32 GPIO3 | divider mid point | battery voltage |

- **No header pins:** solder the wires directly to the ESP32 and MPU6050 pads. Header pins will hit the deck and the cells.
- **Motor noise:** a 0.1 uF ceramic cap across each motor's terminals helps keep resets and IMU noise away.
- **Wrong wheel direction:** do not rewire anything. Fix it in the app: Settings › Wheel test › Flip L / Flip R.

## Where things go in the v2 pod (Edge 70 body)

| Part | Location |
|---|---|
| MPU6050 | front wall inside, at axle height (low) |
| 2S BMS | front wall, just under the deck |
| ESP32-C3 | deck, right side, USB-C at the right slot |
| Mini-360 | on top of the ESP32, with foam tape |
| 2S charger | deck, left side, USB-C at the left slot |
| DRV8833 | on top of the charger, with foam tape |
| 220 uF cap | deck middle |
| Rocker switch | top, behind the phone |

The printed v2 body needs three small hand cuts for the wires:

1. A notch of about 8 x 4 mm in both cell holders, at the front, next to the right motor.
2. A gap in the small front rib under the right cell.
3. A 5 mm hole in the deck, front right.
