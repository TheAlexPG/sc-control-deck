# Control Deck · Light behind the glass

At arm’s length the first read is a single bright speed figure inside a shield instrument. The second read is where the shield is failing, the hull, the heading and any exception in the system lights. At closer range the mounting details, reflections, engraving and key edges tell you who built the ship.

Keep a quiet strip of navigation and the ship and connection state in the same place across the fleet. Put the mode, gear and locks together. Give every shield face its own place on the bezel with the number on a clear backing. One bubble makes one continuous perimeter. Leave the space inside for type. Only bounded quantities get a fill. A compass can turn with heading. Speed gets no end stop.

## Third pass · fixed reach, different construction

Changing ships should never move the landing key under a different finger. All six bridges now share one bottom keyboard in pin order, status on the left, a central nose-up damage display and reserves, drive and flight data on the right. The old split, vertical and mirrored banks cost too much time in a fight. The families keep their proportions, instrument silhouettes, switch edges and mounting details. A jump opens a broad route across the service side while the keyboard stays put.

Read the biggest figure first, then the ship inside its shield envelope. A falling face gets a downstroke and an empty face keeps its outline. The perimeter shows the direction of an impact.

## Fifth pass · centre alarms and quieter frames

Keep the ship name and context line visible. On Flight, fit the translucent alarm stack inside the silhouette row between the speed units and hull reading. The row follows the dial as the route opens. Elsewhere, centre the same windows on the screen. The most urgent message takes the full width, with room for two smaller messages below. Repeat hits update the open window.

Give RSI uninterrupted aluminium lips. Keep each maker’s materials, with fewer and broader marks where small details break up at tablet scale.

## Six ways to build a bridge

| Assembly | Maker | What to remember |
| --- | --- | --- |
| Observatory · suspended centre with instruments on both wings and a low keyboard | RSI | A blue orbital glass with a fine compass limb and a luminous split shield rim |
| Observatory | Crusader | A broad sky-blue nacelle with paired swept wings and soft instrument pods |
| Observatory | Origin | Porcelain, smoked teal indices, concentric machined watch rings and a hairline chapter dial |
| Combat · narrow lamp rack, broad central sight, armoured switches | Aegis | A deep armoured octagon with heavy corner clamps and ice-green edges |
| Combat | Anvil | Cut green phosphor rails, registration marks and a carrier-style stencil bezel |
| Workshop · recessed tools on a bolted service plate | Drake | Amber glass, a cracked corner, rusted seams, cable runs and mismatched repairs |
| Workshop | Greycat | A recessed tool gauge with a knurled rim and tough rubber switches |
| Freight · stacked service modules and block switches | MISC | Cyan laminated vanes around a square load frame, tidy seams and segmented meters |
| Freight | Argo | Ice-blue live data inside dark steel jaws with yellow safety paint |
| Driver · wide visor and low switches | Mirai | A magenta racing visor with raked luminous cuts and a broad digital speed field |
| Driver | Consolidated Outland | A warm copper speed binnacle with double pinstripes over deep petrol upholstery |
| Atrium · broad central jewel, translucent side galleries | Aopoa | Nested jade leaves growing around a translucent seed |
| Atrium | Esperia | A cold violet crystal cut into opposed blades with sharp seams |
| Atrium | Banu | Gilt filigree and scalloped rings lit from inside a wine-dark setting |

## Fourth pass · what the pilot touches

Keep the six assemblies and the reach of the third pass. Carry the construction of the central gauge out to the panel lips, switch caps and header. Give the ship more of the clear space inside the gauge. The rim has its own narrow channel outside the navigation and keys.

| Maker | Construction and light |
| --- | --- |
| RSI | Brushed blue aluminium, smoked glass and a recessed blue light channel. |
| Aegis | Cast armour, black seals and captive steel screws. Heavy paired clamps lock in. |
| Anvil | Scuffed olive paint over alloy with stencilled landings and rubber grips. Phosphor builds in steps. |
| Drake | Oxidised steel, patched glass and exposed cable. Relays catch unevenly. |
| Origin | Porcelain, polished champagne metal and sapphire glass. A fine reflection passes once. |
| Crusader | Moulded enamel pods, satin aluminium and recessed blue diffusers. Light spreads softly from the centre. |
| MISC | Ribbed polymer, aluminium extrusions and recessed gold contacts. Modules energise in banks. |
| Mirai | Carbon twill, tinted resin and dichroic edges. Short, sharp ignition. |
| Argo | Dark cast iron, abraded safety paint and ribbed rubber. Light moves in blocks. |
| Consolidated Outland | Stitched petrol leather, copper piping and instrument glass. Warm dial illumination. |
| Aopoa | Veined jade, translucent membranes and luminous nodes. Light grows out along the veins. |
| Esperia | Obsidian, split violet crystal and cold foil. Blade edges catch light in succession. |
| Banu | Wine lacquer, braided gold wire and turquoise settings. Beads warm up in sequence. |
| Greycat | Knurled steel, stippled plastic and rubber boots. A tired lamp warms unevenly. |

## Interaction

On boarding, the header, gauge and panel lights wake in sequence. At rest the deck is still. During alignment the two banks around the ship follow spool and calibration. The rim shows the journey during travel and the glass fades on arrival. A hit interrupts the light on its own side. Alarms take priority over decoration. Live figures, alerts and controls stay available throughout. Normal systems get a compact light and a name. Trouble gets a distinct mark, colour and word.

Systems becomes a bank of readable switch states and weapon stations. Pilot puts vitals, surroundings and mission progress on one console. Actions pairs each command with its pin. Style is a showroom of miniature instrument faces. Link puts language within one tap of the setup instructions and keeps the unofficial notice visible. English and Ukrainian share the same clearances.

## Eighth pass · warp inside the instrument

For each size and style, paint four bitmaps once — the maker’s collar, radial trails, edge light and shock wave. A fixed layer clips the glass to the bezel. At 25 fps only the tunnel draw layer reads the clock. Three collars and four sets of trails grow with the square of their age from a point ahead of the nose. Reuse the wave twice at entry and arrival.

Keep the progress rim on telemetry. A fault replays a narrow strip of the recorded instrument with the red and cyan channels offset. The soft pools, figures and alarms stay outside that strip. Never feed the warp clock into panel lights, the keyboard or layout. Idle and alignment need no timer.

## Four arrangements

`Form.kt` picks one by the window, and scales it when the window is smaller than it needs.

- **Wide** (at least 1180 x 720 dp): the cockpit described above.
- **Tall** (740 x 1040): the main instrument takes the top half, lamps in two rows, gauges below, keys in two rows, tabs at the bottom. On an iPad the lamps shrink to one line, because the instrument must not.
- **Phone** (380 x 690): one line shows only the lamps that are not green. The readings of all four shield faces stand above and below the instrument, so that it can be as wide as the phone.
- **Strip** (780 x 350): tabs on a rail at the left, instrument, gauges and keys side by side.

During a jump the route replaces gauges. It never takes height from the main instrument, where the warp is.
Lists scroll on a phone, switches and keys keep their full touch size, and type goes down to 11 sp instead of 14.
