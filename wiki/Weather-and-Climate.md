# Weather and Climate

In a Terrain Diffusion overworld the weather is **regional**: rain, snow and thunderstorms are local, they move across the land with the wind, and every place has its own temperature, humidity and wind. This replaces vanilla's single world-wide weather cycle.

This page explains what the weather does and how the numbers you see are worked out. Everything here comes from the mod's code (`weather/` package). For the on-screen display see [[HUD Settings and Maps]]; for clouds drawn by shader packs see [[Shaders and Photon]]; for other mods see [[Compatibility]].

**Contents**
- [When regional weather runs](#when-regional-weather-runs)
- [The layers of the weather](#the-layers-of-the-weather)
- [Climate: the starting point](#climate-the-starting-point)
- [Moving weather systems](#moving-weather-systems)
- [The weather simulation (300 km around you)](#the-weather-simulation-300-km-around-you)
- [Rain, snow and thunder](#rain-snow-and-thunder)
- [Clouds](#clouds)
- [Seasons](#seasons)
- [Temperature where you stand](#temperature-where-you-stand)
- [Humidity](#humidity)
- [Wind where you stand](#wind-where-you-stand)
- [Gusts](#gusts)
- [Wet ground and puddles](#wet-ground-and-puddles)
- [Wind sounds](#wind-sounds)
- [Calendar and time of day](#calendar-and-time-of-day)
- [The `/weather` and `/td-weather` commands](#the-weather-and-td-weather-commands)
- [What the weather changes in the game](#what-the-weather-changes-in-the-game)
- [What is not there (yet)](#what-is-not-there-yet)
- [Quick reference](#quick-reference)

---

## When regional weather runs

Regional weather runs when **all** of these are true:

| Condition | Details |
|---|---|
| The world is a Terrain Diffusion world | It starts when the overworld of a Terrain Diffusion world loads. |
| You are in the overworld | The Nether and the End keep vanilla behaviour. |
| `weather.regional=true` | In `config/terrain-diffusion-mc.properties` (the default). Set it to `false` for vanilla's world-wide weather. |
| The server runs the mod | In single player that is always the case. On a server without the mod you get vanilla weather. |

The server works the weather out and sends each player the weather where they stand **once a second** (every 20 ticks). If the client hears nothing for 100 ticks (5 seconds) it falls back to vanilla weather and the weather display hides itself.

Nothing about the weather is saved. After a restart the weather starts again from the large-scale pattern, which is the same for the same world seed and game time.

## The layers of the weather

The weather is built in layers, from the largest scale to the block you stand on:

| Layer | Scale | What it gives |
|---|---|---|
| **Climate** | cells of 256 model pixels (about 7.7 km of real terrain) | Mean annual temperature, annual precipitation and mean ground height of the area, taken from the diffusion model's output |
| **Moving systems** (`WeatherModel`) | 9 km to 900 km | Where it rains, warm and cold spells, the steering wind, cloud layers; the same everywhere for every player |
| **Simulation** (`WeatherSim`) | 3 km cells, 300 km around each player | Air carried by the wind: air masses, cloud and rain drifting, the ground acting on the air |
| **Local** (`WeatherService.local`, `LocalWind`) | blocks, out to 192 blocks around you | Temperature at your height, humidity, wind shaped by hills, trees and buildings, gustiness |
| **Client** (`ClientWeather`) | your game | Smooth easing, gusts and lulls, cloud drift, water on the ground |

## Climate: the starting point

The diffusion model produces four climate variables for every place along with the elevation. The weather uses all of them, read from the drainage network's coarse cells:

- **mean annual temperature** (°C) at the mean ground of the cell;
- **mean annual precipitation** (mm);
- **temperature seasonality** (WorldClim BIO4: the standard deviation of the 12 monthly mean temperatures × 100), for the [seasons](#seasons);
- **precipitation seasonality** (WorldClim BIO15: the coefficient of variation of the 12 monthly totals, %), for the rain seasons;
- **mean ground elevation** (m) of the cell (the sea surface counts as 0 for the climate; the simulation also knows the sea floor, so it can tell sea from land).

Values are blended smoothly between cell centres. Where the climate is not known yet (terrain not generated), the weather uses 10 °C and 700 mm.

The same climate also decides the biome (see [[Biome Selection]]), so the weather and the biomes agree: a rainforest gets rain often, a desert rarely.

## Moving weather systems

`WeatherModel` gives the large-scale weather as a function of place and game time. It is the same for every caller, so every player and every place agree without anything being stored.

### The steering wind

The whole pattern drifts with a **steering wind**:

| Property | Value |
|---|---|
| Changes every | 1800 game seconds (36,000 ticks, one and a half game days), blending smoothly from one value to the next |
| Direction | Within about 70° of eastward (weather mostly comes from the west) |
| Blocking spells | In 15 % of periods the wind comes from a quite different direction |
| Speed of the weather over the ground | 40 to 120 world metres per game second (about 2.4 to 7.2 km per real minute) |

### The noise fields

The weather is made of moving, evolving noise fields of different sizes:

| Field | Size | Time scale | Used for |
|---|---|---|---|
| Synoptic systems | 500 km | 3600 s | Large moist and dry areas (lows and highs) |
| Rain bands | 90 km | 1500 s | Bands inside the systems |
| Storm cells | 9 km | 300 s | Where thunderstorms form |
| Warm and cold spells | 900 km | 6000 s | Temperature departures |
| Patches | 45 km | 2400 s | Altocumulus and fair-weather cumulus patches |
| Jet streaks | 160 km | 5000 s | Streaks of high cirrus |

### How often it rains

The rain is placed so that **the share of the time it rains follows the place's climate**:

- base share: `0.02 + 0.16 × precipitation / 800 mm`, kept between 2 % and 45 %;
- **up a slope** facing the steering wind it rains more (up to twice as often), **down a slope** less (down to half);
- **rain shadow**: when the highest ground 15 km or 35 km upwind stands more than 300 m above the place, the share is cut by up to 70 %;
- the final share is kept between 0.5 % and 70 %.

The model works out the moisture field's distribution once per world seed, so these shares come out true to the climate.

## The weather simulation (300 km around you)

On top of the moving systems, `WeatherSim` simulates the air itself on a grid that moves with the wind.

| Property | Value |
|---|---|
| Cell size | 3 km |
| Tiles | 32 × 32 cells (96 km), fixed to the world, so nearby players share their weather |
| Simulated area | 300 km around every player |
| Edge ring | another 100 km held at the large-scale weather: the air that flows in |
| Step | every 100 ticks (5 seconds), on a background thread |
| New ground | run forward 60 steps of 80 seconds (80 minutes of simulated time) before it is shown, so it appears fully developed |
| Unused tiles | dropped after 48 steps (4 minutes) nobody needs them |

What the simulation does each step:

- **Transport.** Every field is carried from upwind: low cloud, rain and storms with the wind near the ground, the middle cloud layer 1.3 times and the high layer 1.7 times as fast (the faster winds aloft). Cloud raised in one place drifts on and lingers while the air stays moist: plumes downwind of hills, anvil cirrus carried away from storms, rain bands that move as one.
- **Air masses.** Air takes on the temperature and moisture of the surface under it, quickly when the surface is warmer (it stirs the air) and slowly when colder, and drifts back to the large-scale air mass over about four hours of play. Over the sea the surface is the water; over land the land, the day's heating included. Rain takes water out of the air.
- **The boundary layer.** It is deep (up to 3000 m) over land heated by the sun and over sea warmer than the air. Cold air flowing off land over warmer sea gets a deeper and deeper layer with distance: a clear strip off the coast, then **cloud streets**, then **open cells** further out. Warm moist air over colder water turns to stratus and fog.
- **Cloud** forms where the boundary layer reaches its condensation level (about 125 m higher for every degree between the air temperature and the dew point). It forms quickly and dries quickly in sinking air.
- **The ground.** Air rising up a slope makes cloud and rain; air sinking in the lee of a range dries out (rain shadow, gaps in the cloud); a strong wind over a ridge in stable air sets up **lee waves**.
- **Storms** come from the large-scale weather, from warm moist air over hot ground (air warmer than about 14 °C and moisture above about 8 g/kg) and from cold air over a much warmer sea.

Where the simulation has no tiles yet, the moving-systems model is used directly.

## Rain, snow and thunder

Every place has a **rain level** from 0 to 1 that changes smoothly in space and time.

| Threshold | Meaning |
|---|---|
| rain level above **0.15** | Rain or snow falls (snow settles, you see rain, the ground gets wet). Below it nothing falls: the faint edges and tails of rain areas bring no rain. |
| thunder level above **0.3** | A thunderstorm stands over the place: lightning can strike there. |

On the client the rain you see rises from 0 at the 0.15 threshold to full strength at rain level 1. The thunder you see is the thunder level times that visible rain.

**Thunderstorms** form in heavy rain (rain level above 0.4) inside a storm cell, where it is warm (from about 10 °C, fully at 22 °C) and wet (more with more annual precipitation), and more readily up slopes. Rain bands and storms also blow harder: they add 3 m/s (rain) and 4 m/s (thunder) to the wind in its own direction.

**Rain or snow** is decided by vanilla's rule for the biome: snow when the biome's temperature is below 0.15. For the mod's biomes the biome temperature is the **real air temperature** with the season: `0.15 + 0.045 × (T − 1 °C)`, so snow falls at about **1 °C and below**. On the server `T` is worked out at each block (the climate carried to the block's height by the lapse rate, plus today's weather); on your client it is the temperature the weather display shows, for whether you see rain or snow. Permanent ice and sea ice (biomes whose own temperature is 0 or below, and the five sea-ice biomes with vanilla's frozen-sea patches) take the colder of the air and their own temperature shifted by today's weather, so they are never warmer than the land beside them. **Lakes and rivers freeze only on cold days**: the day's mean at or below −2 °C, or the air at or below −5 °C (and the air below the snow line, as vanilla asks); a frosty night in a mild winter brings snow but leaves the water open. Vanilla's cooling with altitude is switched off for the mod's biomes, because the model's climate already includes altitude.

**Thaw.** Vanilla melts snow and ice only by block light, so snow from a cold winter would stay all year. Where the air at the ground is at least 3 °C, each column vanilla picks for snowfall (the same columns at the same rate) loses one snow layer; its ice turns back to water when, in addition, the day's mean is above 0 °C. Only plain snow layers, and plain ice lying on water or with water beside it (what freezing makes: ice placed on dry ground stays), in the mod's biomes that are neither permanent ice nor sea ice; snow blocks, packed ice and blue ice are left alone.

**Rivers** run faster after rain upstream: the current is increased by up to 60 % by the rain of the last ten minutes at that place.

## Clouds

The weather describes the sky in several layers. Without a shader pack you see vanilla clouds; with a shader pack that reads the weather (see [[Shaders and Photon]]) every type is drawn.

| Layer | Types | Where it comes from |
|---|---|---|
| Low, heaped | Fair-weather cumulus, towering cumulus, cumulonimbus | Sun heating the ground on warm afternoons (none in the cold, in very dry air or over the cooler sea); storms |
| Low, layered | Stratocumulus, stratus, nimbostratus, fog | Steady frontal rain (nimbostratus), damp still air at night and in the morning, cool air, warm air over cold water |
| Middle | Altostratus, altocumulus | The cloud shield ahead of and over the rain; patches where the air aloft is moist; storm outflow |
| High | Cirrus, cirrostratus | Further ahead of the rain still; streaks along the jet; anvils of storms |
| Wave clouds | Lenticular | In the lee of high ranges (ridge above about 900 m) in a strong wind with moist air, not in rain |
| Organisation | Cloud streets, open cells, lee-wave bands | From the simulation, see above |

The systems' cloud cover goes from clear to overcast over a wide fringe (tens of kilometres, several minutes of play), so partly cloudy skies are common.

**Vanilla clouds drift with the regional wind** at your position (not the sheltered local wind), instead of always westward: 10 m/s of wind moves them about one block per second.

## Seasons

The weather follows the 365-day calendar (`Seasons`). **The world has one hemisphere**: everywhere January is midwinter and July midsummer, as the calendar says. Nothing uses a latitude; how strong the seasons are comes from each place's climate.

| Part | How |
|---|---|
| Temperature cycle | The day's mean temperature runs `A × −cos(2π (day − coldest day) / 365)` around the annual mean. The half-range starts from `1.43 × BIO4 / 100` (for a sine-shaped year). The terrain model's BIO4 depends almost only on the mean temperature (14 °C SD in the cold, 7.6 at 10-15 °C, about 5 above 26 °C), right in cold and temperate climates but too high in the wet tropics and too low in hot deserts, so it is corrected: warm and humid places (sea-level mean 20-25 °C and up, P/PET 0.7-1.4 and up) keep down to 15 % of it (rainforests about 1 K); hot dry places (P/PET under 0.25-0.5) get up to 1.4 times it, but no warmest month above a 38 °C mean; wet temperate places (P/PET 0.8-1.5, mean 4-8 °C and up) keep 65 %. The result: about 13 K in a continental interior, 9-10 K around the Mediterranean, 10 K in a hot desert, 8 K on a wet temperate coast, 1 K in a rainforest. The coldest day is 27 days after the winter solstice inland, up to 37 days in maritime and tropical climates. |
| Sea surface | The sea's half-range comes from its own mean temperature, `0.45 × (27 − T)` between 0.7 and 5.5 K (the model's seasonality is a land climate's), coldest on 3 March and warmest in early September; air off the sea damps coasts. |
| Warm and cold spells | Away from the tropics they swing up to 1.4 times as far in midwinter and 0.6 times in midsummer; the upside of a hot summer's spells is damped (by up to half above a 28-36 °C day mean). |
| Rain season | The share of the time it rains is multiplied by a seasonal factor whose yearly mean is 1. Its strength comes from BIO15, its timing from the climate: winter rain (peak mid-December) where the rain is strongly seasonal (BIO15 45-65 % and up) and it is warm-temperate, sub-humid and not too continental (Mediterranean, hot ones included); spring rain (mid-March) in warm deserts; summer rain (20 July) where it is warm, humid enough and the rain strongly seasonal (monsoon, savanna); summer showers (5 July) where the year is continental; late autumn (10 November) elsewhere (oceanic, rainforest). Mixed climates blend smoothly. A wet season may rain up to 85 % of the time and a dry season down to 0.2 %; a precomputed gain keeps the year's mean share of rainy time at the climate's (totals within about 10 %). |
| Dry and wet seasons | Humidity and thunderstorms follow the season's rain; a dry season gives the day-night swing of a drier climate. |
| Sun | An effective latitude (from the sea-level temperature and `A`, 0 to 70°) makes the day-night swing up to 30 % larger in summer and smaller in winter (up to 70 % smaller from 50-70°, where winter days are short), and places the sun for the atmosphere data. Vanilla's day length (20 minutes, sunrise 06:00, sunset 18:00) is unchanged. |
| Underground | Caves keep nearly the annual mean: 10 % of the season reaches them. |

Examples from the model with the terrain model's own seasonality (mean daily maximum, January / July): Mediterranean lowland about 13 / 37 °C (16 / 32 on the coast with the sea air), with summer rain under 6 % of the year's; humid continental about −4 / 23 °C; subarctic about −25 / 19 °C; temperate with 600 mm about 4 / 28 °C; hot desert about 23 / 45 °C with its rain in spring; rainforest 27 / 30 °C all year. A monsoon climate gets 60-75 % of its rain from June to September.

`weather.seasons.scale` in `config/terrain-diffusion-mc.properties` scales the temperature cycle (1 = the climate's own, 0 = none, up to 2). `/time set` moves the season with the calendar; the simulation takes the new season at once after a jump of more than two days.

## Temperature where you stand

The temperature on the weather display and in `/td-weather` is worked out by `WeatherService.local` at your **eye position**:

1. **Climate at your height.** The climate's mean annual temperature is given at the mean ground of its cell. It is carried to your eye height with a **lapse rate** that depends on how wet the climate is:

   `lapse = -6.5 + 0.0015 × precipitation` °C per km, kept between -9.8 and -4.0.

   So a dry climate cools by 6.5 °C per kilometre of height, a wet one (about 1670 mm or more) by 4.0 °C. Your height is measured above sea level in world metres (blocks × metres per block, which depends on the world scale); below sea level counts as sea level.

2. **Today's weather.** The weather adds a **temperature anomaly**, made of:

   | Part | Size |
   |---|---|
   | Season | the day's mean against the annual mean, see [Seasons](#seasons) |
   | Warm and cold spells | up to about 6 °C either way, over hundreds of kilometres and hours of play |
   | Rain-cooled air | -2.5 °C at full rain |
   | Day-night swing | `(3.5 + 5 × aridity) × sun × day phase × (1 - 0.7 × cloud)`, sun 0.7 to 1.3 by season |

   Aridity goes from 0 (1200 mm a year or more) to 1 (200 mm or less), so the swing is about 2 °C either way in wet climates and up to 7 °C in deserts, damped by up to 70 % under full cloud. Once the simulation runs, the anomaly is the difference between the simulated air temperature and the climate, so it also includes air masses carried by the wind (cold air off the land, warm air off the sea).

3. **Underground.** If you are enclosed (a roof over you and no sky light at your eye) and the surface is more than 4 blocks above your eye, the air keeps the mean temperature of the surface above you: the day-night swing is left out, the season counts only 10 % and the rest of the anomaly (warm and cold spells, rain cooling) 30 %.

The **day phase** is +1 at 14:00 (the warmest hour) and -1 at 02:00 (the coldest).

The **Minecraft temperature** of the mod's biomes follows the air temperature, 0.045 per °C, with 0.15 (the snow line) at 1 °C; see [Rain, snow and thunder](#rain-snow-and-thunder).

## Humidity

Relative humidity follows the temperature through the day: the day's moisture (its dew point at the day's mean temperature) is held, so humidity is **high at dawn and lowest in the afternoon**.

- The day's humidity comes from the climate (about 30 % to 80 %, more in wet climates), is higher near rain and cloud, and lower in the fair weather far from the rain bands.
- In rain (rain level above 0.15) out in the open it is at least 88 % plus 10 % of the rain level.
- Underground it is at least 80 %.
- It is kept between 5 % and 100 %.

## Wind where you stand

The regional wind is the steering flow (2.5 to 7.5 m/s near the ground, stronger when the systems move faster) plus the turn of the air around lows and highs, plus the push of rain bands and storms. `LocalWind` then shapes it for the place you stand, by scanning the land in **16 directions** at distances of 2, 3, 5, 8, 12, 16, 24, 32, 48, 64, 96, 128 and 192 blocks. On the server it uses the loaded chunks (terrain, water, trees and buildings all count); beyond them, the terrain model's height tiles.

| Effect | What happens |
|---|---|
| **Shelter** | Hills, walls and trees on the side the wind comes from slow it, the more the higher they rise above your eye for their distance. Behind a low rise (10°) about 0.7 of the open wind, a wall close by (25°) about 0.3, a forest interior (35° and more) about a tenth. |
| **Exposure** | Out of any lee, on crests and cliff tops with nothing higher upwind, the wind blows up to 1.6 times the open wind. |
| **Channelling** | Where the land is open only along a line (a valley, a street, a forest aisle), the wind turns to blow along it, towards the end nearest its own direction. |
| **Height above the surroundings** | Standing more than 2 blocks above the mean of the tops around you (within 16 blocks), the wind grows, up to 1.6 times. |
| **Altitude** | The wind grows with height above sea level: 1 + altitude / 2500 m, up to 2.2 times. Summits and high plateaus are windy. |
| **Roofs** | Under a roof only what blows through the openings is left: the wind is multiplied by (sky light / 15)². A closed room or cave with no sky light has no wind. |
| **Cap** | The local wind never exceeds 45 m/s. |

`/td-weather` reports "(under cover)" when something is overhead and "(enclosed)" when no sky light reaches you.

## Gusts

The server also works out how **gusty** the wind is where you stand (the spread of gusts and lulls relative to the mean, from 0.06 to 0.6):

| Source | Adds |
|---|---|
| Base | 0.10 |
| Rough surroundings (trees, buildings, broken ground within 16 blocks) | up to 0.20 |
| Being in the lee of something | up to 0.15 |
| Afternoon heating under a clear sky | up to 0.12 |
| Thunderstorm | up to 0.25 |
| Rain | up to 0.08 |
| Still, clear night (from about 21:10 to 06:50 on the game clock, cloud under 50 %) | the total is multiplied by 0.8 |

Your game turns this into actual gusts and lulls from noise on three time scales (about 20, 6 and 2 seconds), different in every game. Gusts are sharper than lulls: peaks of about 1.3 times the mean in the open and 1.7 times among trees and buildings. The wind also veers a little either way, light winds most. The weather display shows the strongest gust of the last **10 seconds**.

## Wet ground and puddles

Your client keeps track of the water on the ground around you. It is used by the patched Photon pack to draw wet surfaces and puddles (see [[Shaders and Photon]]).

| Store | Holds | Fills | Empties |
|---|---|---|---|
| Wet film on surfaces | 1.5 mm | Rain wets surfaces within a few game minutes, even a drizzle | Evaporation, plus soaking into the soil (0.15 mm per game hour above 0 °C) |
| Puddles in hollows | 8 mm | The rain that surfaces cannot hold runs into the hollows (2.5 times the rain) | Evaporation, plus soaking away (1 mm per game hour above 0 °C) |

Rain intensity is taken as `8 × rain²` mm per game hour. Snow does not wet the ground.

**Evaporation** follows the sun (its height, thinned by cloud), the wind and how dry the air is: about 0.7 mm per hour at a sunny, breezy noon, 0.15 under a grey sky, a few hundredths on a still, humid night. In practice, once nothing falls:

| Conditions | Wet ground dries in about | Puddles dry in about |
|---|---|---|
| Sun and wind | 1.5 minutes of play | 4 minutes |
| Grey sky | 3 minutes | 6 minutes |
| Still, humid night | 8 minutes | 7 minutes |

Nothing dries in a frost, and puddles are not shown while frozen (they fade out between about +1 °C and -1 °C).

## Wind sounds

The mod plays the wind where you stand, from eight sounds that are synthesized (no recordings; made by `scripts/generate_wind_sounds.py`). They play in the **Weather** sound category, only in the overworld while regional weather runs.

| Sound | Starts at about | Notes |
|---|---|---|
| Breeze | 2 m/s | The wind itself, layer centred on 3.5 m/s |
| Moderate wind | | Centred on 7 m/s |
| Strong wind | | Centred on 13 m/s |
| Gale | | Centred on 22 m/s (subtitle "Gale howls") |
| Gust swell | | Played once at the onset of each gust (subtitle "Wind gusts") |
| Rustling leaves | 1.5 m/s | Where leaves are around |
| Whistling grass | 3 m/s | Where grass, ferns, dry grass or bushes are around |
| Blowing sand or snow | 6 m/s | Where sand is around, or snow when the air is below -2 °C; not when wet (subtitle "Sand blows") |

How it works:

- **Silent below 2 m/s** (calm and light air). Loudness grows with the logarithm of the speed and is full at 28 m/s. The four wind layers crossfade smoothly by speed.
- **Gust swells** play when the wind rises more than 18 % above its mean, at most once every 2.5 seconds and three at a time.
- **Shelter**: 17 rays from your eye (8 level, 8 rising at 45°, 1 straight up) look up to 12 blocks for walls and roofs; leaves let 85 % through per block. In a building or a slot canyon the bright layers give way to a low roar, everything is quieter and lower pitched. Deep in rock (from about 4 to 24 blocks of rock overhead, far from any opening) nothing is heard. Under water the wind is silent.
- **Exposure** (0.8 to 1.45): louder on high ground (up to 30 % more between 300 m and 2500 m above sea level) and on open land: mountain peaks +15 %, mountains and ice +10 %, beaches, oceans, deserts, badlands and snowy plains +8 %, plateaus and hills +5 %; quieter in jungles and swamps (-12 %) and forests (-8 %). The land type comes from the biome's `c:` tags.
- **What grows around** is sampled from 16 random columns within 14 blocks every tick and averaged over about two seconds.

Volume follows the **Weather** slider in Music & Sounds plus the mod's own sliders (see [[HUD Settings and Maps]]). Nothing plays when the Weather or Master volume is at 0.

## Calendar and time of day

The mod counts a **365-day calendar** from the overworld clock:

- Day 0 is **1 January of Year 1**; every game day counts, sleeping included.
- The date changes at 06:00 on the game clock (every 24,000 ticks).
- Months have their usual lengths (31, 28, 31, 30, ...); there are no leap years.
- It is shown as "14 Mar, Year 1" by the calendar display ([[HUD Settings and Maps]]).

Time of day used by the weather: tick 0 of a day is 06:00, 6000 is noon, 18,000 is midnight; one game hour is 1000 ticks.

## The `/weather` and `/td-weather` commands

**`/weather clear|rain|thunder`** (vanilla) still works and overrides the regional weather **everywhere** for its duration:

| Command | Effect while it lasts |
|---|---|
| `/weather clear` | No rain or thunder anywhere; cloud cover at most 30 % |
| `/weather rain` | Rain level at least 0.8 and full cloud everywhere |
| `/weather thunder` | Full rain and a thunder level of at least 0.8 everywhere |

When it runs out, the regional weather returns.

**`/td-weather`** reports the weather where it is run, in one line of this form:

```
<date>: <T> °C (<±anomaly> against the annual mean, of which season <±season>), humidity <h>%, rain <r>%, thunder <t>%, cloud <c>%;
wind here <v> m/s from the <direction>, gustiness <g>[ (under cover)|(enclosed)]; regional wind <v> m/s from the <direction>
```

It gives the date, the temperature and its departure from the annual mean (and how much of that is the season), humidity, rain, thunder and cloud levels, the local wind (speed, the direction it comes from, gustiness, "(under cover)" or "(enclosed)"), and the regional wind. It only works in a Terrain Diffusion overworld with `weather.regional=true`.

## What the weather changes in the game

| Game system | Under regional weather |
|---|---|
| Sky darkening, rain and snow you see | Follow the weather where you stand |
| Thunder darkening | Follows the thunder level where you stand |
| Snow layers | Settle only where it snows at that place (air at about 1 °C or below); melt a layer at a time above about 3 °C |
| Water freezing | On days with a mean of −2 °C or below (or air at −5 °C); the ice melts again above about 3 °C once the day's mean is above 0 °C |
| Lightning strikes | Only in chunks under a thunderstorm |
| The game's "is it raining here" check | Asked of the weather at that block |
| Vanilla clouds | Drift with the local wind |
| River current | Faster after rain upstream |
| Vanilla's world-wide weather cycle | Switched off; the world-wide rain and thunder levels are 0 unless a `/weather` command is in force |

## What is not there (yet)

These are **not** on this branch:

- **Seasons are a first version.** The terrain model's seasonality hardly tells oceanic from continental climates of the same mean temperature, so a dry-ish temperate place gets central-European winters and the coldest interiors stop near −25 °C in January; monsoons peak in July rather than before the rains; monsoon and desert rain totals can run up to about 10 % above the climate's; leaf colours do not change.
- **No felt temperature, wind chill or temperature effects on players.** The display shows the air temperature.
- **No wind hazards.** The wind does not push, slow or blind players or mobs (only river water carries things).
- **Rain does not put out fires locally.** Fire still asks vanilla's world-wide rain flag, which under regional weather is only set by `/weather rain` or `/weather thunder`.
- The simulation radius is fixed at about 300 km.
- A few `weather.*` keys are read from `config/terrain-diffusion-mc.properties` for weather work still in development (`weather.physics`, `weather.micro`, `weather.fine`, `weather.sim.radiusKm`, `weather.calibration`, `weather.debug.perf`). On this branch they change nothing; only `weather.regional` matters. See [[HUD Settings and Maps]] for every config key.

Known quirk: wind on exposed summits and in canyons can read unrealistically high (well over 150 km/h on an alpine scree slope, for example).

## Quick reference

| Quantity | Value |
|---|---|
| Weather update sent to each player | every 20 ticks (1 s) |
| Client falls back to vanilla after | 100 ticks (5 s) without an update |
| Simulation step | every 100 ticks (5 s) |
| Simulation cell / radius / edge ring | 3 km / 300 km / 100 km |
| Rain falls above rain level | 0.15 |
| Thunderstorm above thunder level | 0.3 |
| Lapse rate | -6.5 + 0.0015 × precipitation °C/km, between -9.8 and -4.0 |
| Warmest / coldest hour | 14:00 / 02:00 |
| Day-night swing | 3.5 °C (wet) to 8.5 °C (dry) either way, up to +30 % in summer and −70 % in a high-latitude winter, up to 70 % less under cloud |
| Warm and cold spells | up to about 6 °C either way |
| Rain cooling | -2.5 °C at full rain |
| Minecraft temperature (mod biomes) | 0.15 + 0.045 × (T − 1 °C): snow and ice at 1 °C and below |
| Freezing / thaw | water freezes on days with a mean ≤ −2 °C; snow layers melt above 3 °C, ice above 3 °C with a day's mean above 0 °C |
| Seasons | one hemisphere, coldest day ~18-28 Jan, warmest ~mid/late July; amplitude from BIO4 (bias-corrected); sea coldest 3 Mar |
| Steering wind changes every | 1800 game seconds (1.5 game days) |
| Local wind scan | 16 directions, 2 to 192 blocks |
| Local wind cap | 45 m/s |
| Gustiness range | 0.06 to 0.6 |
| Displayed gust | strongest of the last 10 s |
| Wind sounds silent below | 2 m/s |
| Calendar | 365 days, starting 1 Jan, Year 1 |
