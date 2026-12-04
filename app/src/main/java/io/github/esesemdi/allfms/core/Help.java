package io.github.esesemdi.allfms.core;

import java.util.HashMap;
import java.util.Map;

/** Press-and-hold explanations for every key, prompt, field and page, and the FMS overview article. */
public final class Help {
    public static final class Card {
        public final String title, full, body;

        Card(String title, String full, String body) {
            this.title = title;
            this.full = full;
            this.body = body;
        }
    }

    private static final Map<String, String[]> D = new HashMap<>();

    private static void d(String key, String full, String body) {
        D.put(key, new String[] {full, body});
    }

    private static final String NS = " This trainer does not simulate it.";

    static {
        // ---- keyboard --------------------------------------------------------------------------------
        d("K:DATA", "Data key", "Opens the DATA pages: the navigation database, your own pilot data, the disk menu, sensor status, FMS position and system information. Used before flight to check the database is current and to manage stored waypoints and routes.");
        d("K:NAV", "Navigation key", "Opens the NAV pages. NAV 1 shows the FROM, TO and NEXT waypoints with course, distance, crosstrack error, wind and ground speed. It is the page you keep up in flight. From it you reach heading mode, maneuvers (holding, offsets, PVOR) and the approach prompts.");
        d("K:VNAV", "Vertical navigation key", "Opens VNAV: descent (or climb) planning to an altitude at a flight plan waypoint. It gives the distance to top of descent and the vertical speed required. Used to meet crossing restrictions.");
        d("K:DTO", "Direct-to key", "Opens the direct-to page. Choose a flight plan waypoint by its number or type any identifier, and the FMS builds a new leg from your present position straight to it. Used for every \"proceed direct\" clearance and to fix a plan that has gone wrong.");
        d("K:LIST", "List key", "With the cursor on a waypoint field, LIST offers nearby airports, NDBs, intersections, VORs and pilot waypoints to pick by number, plus airways from the waypoint above the cursor, a *GAP*, and stored routes to copy. Used when you do not know or do not want to type an identifier.");
        d("K:PREV", "Previous page key", "Goes back one page in a set (the title shows 2/4 and so on). On the waypoint page it steps back through waypoints that share an identifier.");
        d("K:NEXT", "Next page key", "Goes forward one page in a set. On the waypoint page it steps through waypoints that share an identifier.");
        d("K:FUEL", "Fuel key", "Opens the FUEL pages: weights, fuel on board, fuel flow, fuel needed to destination, reserve on arrival, endurance and range. The FMS counts fuel down from the figure you enter, so the first job is to confirm fuel on board.");
        d("K:FPL", "Flight plan key", "Opens the flight plan: the ordered list of waypoints the FMS will fly, with course and distance between them, estimated times and altitudes. This is where the route is built and edited. MENU on this page gives DEPART, ARRIVE and the other flight plan tools.");
        d("K:PERF", "Performance key", "Opens the PERF page: true airspeed, ground speed, wind, head or tail wind, temperature and weight. In the aircraft, some installations also compute take-off and landing speeds here; this trainer shows the basic page only.");
        d("K:TUNE", "Tune key", "Opens the TUNE page for the radios the FMS can control: COM, NAV, ADF and the transponder code. Frequencies go into a preselect and are then swapped to active. The NAV preselect also accepts a VOR identifier.");
        d("K:MENU", "Menu key", "Shows the options that belong to the page you are on. On FPL it opens the FPL MENU (compressed view, clearance, DEPART, ARRIVE, store, delete). On NAV it opens MANEUVER. On most other pages it does nothing.");
        d("K:BACK", "Back key", "Erases the last character you typed. With nothing typed, it releases the cursor from the field.");
        d("K:MSG", "Message key", "Opens the MESSAGE page. When the FMS has something to tell you, MSG flashes at the top right of the screen; this key shows the message. Examples: NEXT LEG UNDEFINED, CURRENT LEG EXTENDED.");
        d("K:ONOFF", "On/off and dim key", "Off: switches the unit on and starts the self test. On: opens a small menu with BRIGHT, DIM, CANCEL, DISPLAY and OFF. Switching off needs a second press to confirm, and erases the active flight plan.");
        d("K:PM", "Plus/minus key", "Changes the sign of a number being typed. In the aircraft it is also used to enter a space in text fields. Note there is no decimal point key: decimals are implied by the field (1215 is 121.5).");
        d("K:ENTER", "Enter key", "Stores what you typed into the field holding the cursor. Nothing takes effect until ENTER is pressed. On a waypoint page, ENTER also accepts the waypoint shown.");
        d("K:LETTER", "Letter key", "Types a letter into the field holding the cursor. The letters are in alphabetical order, not typewriter order. If no field has the cursor, nothing happens: select a field with its line key first.");
        d("K:DIGIT", "Number key", "Types a digit into the field holding the cursor. Lists are picked by typing the reference number shown beside the item and pressing ENTER.");
        d("K:LSK", "Line select key", "The five keys on each side of the screen are called 1L to 5L and 1R to 5R. Each acts on whatever the screen shows beside it: an arrow means it opens or does something; a data field means it puts the cursor there.");
        d("K:EMPTY", "Line select key", "Nothing is assigned to this key on this page.");

        // ---- prompts ---------------------------------------------------------------------------------
        d("ACCEPT", "Accept", "Confirms what the page shows. On INIT it accepts the position, date and time and starts navigation. On a waypoint page it confirms this is the waypoint you meant. On DEFINE WPT it stores the new waypoint. On PVOR it starts the maneuver.");
        d("RETURN", "Return", "Goes back to the page you came from without doing anything else.");
        d("RTN", "Return", "Closes the list and goes back to the page you came from.");
        d("NAV DATA", "Navigation database", "Opens DATA/NAV: look up any waypoint, navaid or airport, and review SIDs, STARs, approaches, runways and airways without touching the flight plan. Also shows the database expiry date, which you check before every flight.");
        d("PILOT DATA", "Pilot-defined data", "Opens DATA/PLT: the data you create yourself and the FMS keeps after shutdown. The real unit stores up to 200 waypoints and 200 routes, plus pilot-defined SIDs, STARs, approaches, runways, airports and alignment points. This trainer simulates waypoints and routes.");
        d("CO DATA", "Company data", "A database of routes and waypoints prepared by the operator and loaded from disk, so every aircraft in the fleet has the same company routes." + NS);
        d("DISK", "Disk menu", "Opens the menu for the data transfer unit (DTU): loading the 28-day navigation database, saving and loading pilot data, and downloading maintenance and flight logs." + " This trainer shows the menu but has no disk.");
        d("TAWS", "Terrain awareness and warning system", "Settings for the interface to the terrain warning system, which receives the flight plan from the FMS." + NS);
        d("CABIN DISP", "Cabin display", "Controls what the passenger cabin display shows (map, time to destination and so on)." + NS);
        d("EFIS DISP", "EFIS display", "Controls what the FMS sends to the electronic flight instrument displays." + NS);
        d("UNILINK", "UniLink datalink", "Universal's air-to-ground datalink: text messages, weather and flight plan uplinks." + NS);
        d("MSTR XFILL", "Master crossfill", "In a dual installation, copies initialization, flight plan and fuel data from one FMS to the other so both agree. There is no master and slave; either side can send." + NS);
        d("MAINT", "Maintenance", "Configuration and diagnostic pages for installers and technicians. Pilots do not change anything here." + NS);
        d("SID", "Standard instrument departure", "On DATA/NAV: review any SID in the database, runway by runway, and see its legs. On DATA/PLT: create your own SID (not simulated). To put a SID into the flight plan, use FPL, MENU, DEPART.");
        d("STAR", "Standard terminal arrival", "On DATA/NAV: review any STAR in the database and its transitions and legs. On DATA/PLT: create your own STAR (not simulated). To put a STAR into the flight plan, use FPL, MENU, ARRIVE.");
        d("APPROACH", "Approach", "On DATA/NAV: review any approach in the database: its transitions, inbound course, FAF, end of approach and missed approach legs. On DATA/PLT: create your own approach (not simulated). To load one, use FPL, MENU, ARRIVE.");
        d("RUNWAY", "Runway", "On DATA/NAV: shows a runway's true heading, threshold position, elevation and length. On DATA/PLT: define a runway the database lacks (not simulated).");
        d("AIRWAY", "Airway", "Review an airway: enter a waypoint on it, pick the airway, and see every waypoint along it in order. To use an airway in a flight plan, use LIST, AIRWAYS.");
        d("AIRPORT", "Pilot-defined airport", "Create an airport that is not in the database, such as a private strip. The real unit stores up to 100." + NS + " A pilot waypoint at the field does the job here.");
        d("ALIGN PT", "Alignment point", "A stored position (a gate or ramp spot) used to align an inertial reference system. The real unit stores up to 100." + NS);
        d("WAYPOINT", "Pilot waypoints", "Lists the waypoints you have defined. Select one to see, modify or delete it, or type a new name to create one. A waypoint that is used in the flight plan or a route cannot be changed.");
        d("ROUTE", "Pilot routes", "Lists your stored routes. Select one to view or edit it, or create a new one. A stored route is copied into the flight plan when you want to fly it.");
        d("CO ROUTE", "Company routes", "Routes stored in the company database." + NS);
        d("SID LEGS", "SID legs", "Shows the selected SID leg by leg: headings, altitudes and waypoints.");
        d("STAR LEGS", "STAR legs", "Shows the selected STAR leg by leg.");
        d("APPR LEGS", "Approach legs", "Shows the selected approach: a summary page, then each leg including the missed approach.");
        d("DISK CONTENTS", "Disk contents", "Lists what is on the disk in the data transfer unit. No disk in this trainer.");
        d("DISK LOAD", "Disk load", "Loads a navigation database update or saved pilot data from disk. No disk in this trainer.");
        d("SAVE", "Save to disk", "Writes pilot data or the configuration to disk as a backup or to copy to another aircraft. No disk in this trainer.");
        d("START", "Start data recording", "Starts recording flight data to disk for later analysis. No disk in this trainer.");
        d("FORMAT DISK", "Format disk", "Erases and prepares a disk. No disk in this trainer.");
        d("ERR MSG", "Disk error messages", "Shows errors from the last disk operation. No disk in this trainer.");
        d("MAINT DNLD", "Maintenance download", "Copies the maintenance log to disk for technicians. No disk in this trainer.");
        d("FLT LOG DNLD", "Flight log download", "Copies the flight log to disk. No disk in this trainer.");
        d("NORMAL", "Normal view", "Returns to the normal flight plan page with course, distance, time and altitude for each leg.");
        d("COMPRESSED", "Compressed view", "Shows the flight plan as identifiers only, many to a page. Used to check a long route against the clearance quickly.");
        d("CLEARANCE", "Clearance view", "Shows the flight plan in clearance language: procedures by name instead of every waypoint. Used when reading the route back to ATC.");
        d("DEPART", "Departure", "Opens the DEPART page to choose the departure runway, a SID and its transition from numbered lists. The chosen SID is inserted after the departure airport.");
        d("ARRIVE", "Arrival", "Opens the ARRIVE page to choose the arrival runway, a STAR and transition, and an approach and transition. They are inserted before the destination airport. The last flight plan waypoint must be the destination airport.");
        d("DELETE FPL", "Delete flight plan", "Erases the whole active flight plan. Press twice: the second press confirms.");
        d("DELETE RTE", "Delete route", "Erases this stored route from pilot data. Press twice: the second press confirms.");
        d("CONFIRM DELETE", "Confirm delete", "Press again to erase. Any other key cancels.");
        d("WPT TO DEST", "Waypoint to destination", "For each waypoint, the distance and time remaining from it to the destination. Used for fuel and time checks.");
        d("WPT DEFN", "Waypoint definition", "Lists the coordinates of every waypoint in the plan. Used to cross-check the plan against a chart or an oceanic clearance.");
        d("STORE FPL", "Store flight plan", "Saves the active flight plan as a pilot route so it can be copied back another day. Procedures (SID, STAR, approach) are not stored with it.");
        d("PLT ROUTES", "Pilot routes", "Goes to the list of stored pilot routes.");
        d("PLT RTE", "Copy pilot route", "Opens the list of stored routes; choosing one copies it into the empty flight plan.");
        d("RTE", "Copy route", "Opens the list of stored routes; choosing one replaces the flight plan with a copy of it.");
        d("CREATE ROUTE", "Create route", "Starts a new, empty pilot route. Enter waypoints exactly as on the flight plan page. It is saved as you go.");
        d("APT", "Airports", "Lists the nearest airports, closest first. Type the reference number and ENTER to use one.");
        d("NDB", "Non-directional beacons", "Lists the nearest NDBs, closest first.");
        d("INT", "Intersections", "Lists the nearest enroute intersections, closest first.");
        d("LISTVOR", "VORs / pilot waypoints", "Lists the nearest VORs. Press again to list your pilot waypoints instead.");
        d("AIRWAYS", "Airways", "Lists the airways that pass through the waypoint ABOVE the cursor. Pick one, then pick where you leave it, and every waypoint in between is inserted. Only available when that waypoint is on an airway.");
        d("GAP", "Gap", "Inserts a *GAP* above the cursor: a deliberate break in the flight plan. The FMS will not sequence across it; it warns NEXT LEG UNDEFINED and then holds the last track. Used where the route beyond is not yet known.");
        d("DEL", "Delete", "Deletes the flight plan line that holds the cursor. Press twice: the first press changes to CNFM DEL, the second deletes.");
        d("CNFM DEL", "Confirm delete", "Press again to delete the line that holds the cursor.");
        d("OVFLY", "Overfly", "Makes the waypoint under the cursor a fly-over waypoint: the aircraft crosses it before turning, instead of cutting the corner. An asterisk marks it. Used when a procedure or ATC requires crossing the fix.");
        d("CNCL OVFLY", "Cancel overfly", "Returns the waypoint under the cursor to normal fly-by turning.");
        d("HDG", "Heading mode", "Puts the FMS in commanded heading mode: it stops following the leg and steers the heading you enter. The flight plan stays loaded. Used for ATC vectors.");
        d("CNCL HDG", "Cancel heading mode", "Leaves heading mode. The FMS turns back to rejoin the active leg.");
        d("INTERCEPT", "Intercept", "Arms the FMS to capture the active leg when the commanded heading brings the aircraft onto it. Heading mode then cancels by itself. Used for \"fly heading 230, intercept the track\".");
        d("INTCPT ARMD", "Intercept armed", "The capture is armed. Press again to disarm and stay on the heading.");
        d("MNVR", "Maneuver", "Opens the MANEUVER page: holding pattern definition, PVOR and selected crosstrack (offset).");
        d("ARM APPR", "Arm approach", "Appears within 50 nm of the destination when an approach is in the flight plan. Arming prepares the FMS for the approach: sensor selection and accuracy tighten. The approach then becomes active by itself at the final approach fix.");
        d("ACT APPR", "Activate approach", "Makes the approach active now, for radar vectors to final: the FMS jumps to the final approach leg, goes to heading mode and arms the intercept.");
        d("MISSD APPR", "Missed approach", "Cancels the approach and sequences to the missed approach legs in the flight plan. Pressed when you go around.");
        d("HOLDING DEFN", "Holding definition", "Opens the HOLDING page to define a holding pattern: fix, inbound course, turn direction and leg time, and to arm it.");
        d("PVOR", "Pseudo-VOR", "Lets you fly a chosen course to any waypoint as if it were a VOR radial: pick the waypoint and the desired inbound track. Used for \"intercept the 240 course to BRANDON\".");
        d("CNCL SXTK", "Cancel selected crosstrack", "Removes the offset; the aircraft returns to the flight plan track.");
        d("ARM HOLD", "Arm hold", "Arms the defined holding pattern. Nothing changes until the aircraft reaches the fix; then it enters the hold. If the fix is not in the flight plan the FMS goes direct to it.");
        d("DISARM HOLD", "Disarm hold", "Cancels the armed hold before reaching the fix.");
        d("PROCEED", "Proceed", "Tells the FMS you are cleared onward. The aircraft finishes the circuit and leaves the hold the next time it crosses the fix.");
        d("CONTINUE HOLD", "Continue holding", "Cancels the exit you armed with PROCEED: the aircraft stays in the hold.");
        d("TURN DIR", "Turn direction", "Direction of the turns in the hold. Standard holds turn RIGHT; press to switch to LEFT when ATC or the chart says so.");
        d("DTO LEFT", "Turn left", "Forces the turn toward the direct-to waypoint to be made to the left. Press again for automatic (shortest way). Used when ATC specifies the turn or terrain requires it.");
        d("DTO RIGHT", "Turn right", "Forces the turn toward the direct-to waypoint to be made to the right. Press again for automatic.");
        d("CNCL VNAV", "Cancel VNAV", "Removes the vertical target.");
        d("COM SWAP", "COM active frequency", "The frequency in use. Pressing this key swaps it with the preselect on the right.");
        d("NAV SWAP", "NAV active frequency", "The NAV frequency in use. Pressing this key swaps it with the preselect on the right.");
        d("CLEAR", "Clear messages", "Erases the messages you have read.");
        d("BRIGHT", "Brighter", "Raises the display brightness one step.");
        d("DIM", "Dimmer", "Lowers the display brightness one step, for night.");
        d("CANCEL", "Cancel", "Closes this menu and goes back.");
        d("DISPLAY", "Display options", "In the aircraft, selects video input and display settings on units so equipped." + NS);
        d("OFF", "Power off", "Switches the FMS off. Press again to confirm. The active flight plan is lost; pilot waypoints and routes are kept.");
        d("CONFIRM OFF", "Confirm power off", "Press again to switch off.");
        d("PPOS", "Present position", "Fills in the aircraft's present position as the waypoint's coordinates. Used to mark where you are right now.");
        d("MODIFY", "Modify", "Opens the definition of this pilot waypoint so you can change its position.");
        d("DELETE", "Delete pilot waypoint", "Erases this pilot waypoint. Press twice to confirm. Not offered while the waypoint is in use.");
        d("CONFIRM DEL", "Confirm delete", "Press again to erase this pilot waypoint.");
        d("FPL", "Flight plan", "Goes back to the flight plan page.");
        d("FPLLINE", "Flight plan line", "Puts the cursor on this line. Type a waypoint and ENTER to insert it ABOVE this line; type a higher line number and ENTER to delete from here up to that line; or use DEL and OVFLY, which appear on the right. LIST works from here too.");
        d("DATE", "Date", "The date the FMS is using, from GPS. Checked on INIT because the database validity depends on it.");
        d("UTC", "Coordinated universal time", "The time the FMS is using, from GPS. All FMS times are UTC.");

        // ---- fields ----------------------------------------------------------------------------------
        d("F:INITID", "Initial position identifier", "The FMS proposes the nearest airport to its GPS position. You can type another identifier to set the initial position. In this trainer that also moves the aircraft there, which is how you start from a different airport.");
        d("F:NAVID", "Waypoint identifier", "Type any identifier (airport, VOR, NDB, intersection, pilot waypoint) and ENTER to see its waypoint page. When several share the identifier, NEXT steps through them.");
        d("F:ALT", "Altitude / flight level", "Altitude to be at this waypoint. Type feet (6000) or three digits for a flight level (180). Procedures fill these in themselves; an arrow means at or above. Enter 0 to remove.");
        d("F:DEPRWY", "Departure runway", "Selects the runway list so you can change the departure runway.");
        d("F:SID", "SID", "Selects the SID list so you can choose or change the departure procedure.");
        d("F:SIDTRANS", "SID transition", "Selects the list of enroute transitions of the chosen SID.");
        d("F:ARRRWY", "Arrival runway", "Selects the runway list so you can choose or change the landing runway. Changing it removes an approach to a different runway.");
        d("F:STAR", "STAR and transition", "Selects the STAR list so you can choose or change the arrival procedure.");
        d("F:APPR", "Approach and transition", "Selects the approach list for the chosen runway.");
        d("F:RSEL", "Select route", "Type the number of a route in the list and ENTER to open it.");
        d("F:PWID", "Pilot waypoint", "Type the number of a waypoint in the list to open it, or a new name of up to five characters to create one.");
        d("F:AWREF", "Reference waypoint", "A waypoint that lies on the airway you want to look at.");
        d("F:AWSEL", "Airway", "Type the number of the airway from the list on the right.");
        d("F:DREF", "Reference waypoint", "The known waypoint the new one is measured from.");
        d("F:DRAD", "Radial / distance", "Magnetic radial from the reference waypoint, then the distance in nautical miles. Press ENTER on an empty distance to define by two radials instead.");
        d("F:DWPT2", "Second waypoint / radial", "For a waypoint where two radials cross: the second reference waypoint, then its radial.");
        d("F:DLAT", "Latitude / longitude", "Type the latitude (N4950 is 49 degrees 50 minutes north), ENTER, then the longitude (W09830). More digits add decimals of a minute.");
        d("F:CHDG", "Commanded heading", "The magnetic heading the FMS steers in heading mode. Select, type a new heading, ENTER.");
        d("F:SXTK", "Selected crosstrack", "A parallel offset from the flight plan track. Type L or R and the distance in nautical miles (R5). The aircraft flies that far to the side. Used to go around weather or for an ATC offset. Enter 0 to cancel.");
        d("F:HFIX", "Holding fix", "The waypoint to hold at. It defaults to the TO waypoint; type another identifier to hold elsewhere.");
        d("F:HCRS", "Inbound course", "The magnetic course flown TOWARD the fix on the inbound leg of the hold.");
        d("F:HTIME", "Leg time", "Length of the outbound leg in minutes. 1.0 is standard below 14,000 ft. Type 15 for 1.5.");
        d("F:PWPT", "PVOR waypoint", "The waypoint to fly to. It defaults to the TO waypoint.");
        d("F:PCRS", "Desired track", "The magnetic course to fly inbound to the waypoint.");
        d("F:DTO", "Direct-to waypoint", "Type the reference number of a flight plan waypoint from the list, or any identifier, and ENTER. A waypoint not in the plan is inserted ahead of the current TO waypoint.");
        d("F:VWPT", "VNAV waypoint", "The flight plan waypoint the altitude applies to. Type its name or its flight plan number.");
        d("F:VALT", "Target altitude", "The altitude to reach. Feet, or three digits for a flight level.");
        d("F:VOFF", "Offset", "Distance before the waypoint at which to be level, in nautical miles. Used for \"cross 10 miles before...\".");
        d("F:FBOW", "Basic operating weight", "Empty aircraft plus crew and equipment, in pounds.");
        d("F:FPAX", "Passengers", "Number of passengers. The FMS multiplies by a standard weight (190 lb here).");
        d("F:FCARGO", "Cargo", "Baggage and cargo weight in pounds.");
        d("F:FFOB", "Fuel on board", "Total fuel in pounds, read from the gauges. The FMS has no fuel quantity sensor: it subtracts measured fuel flow from this figure, so it must be confirmed before every flight.");
        d("F:TCOMP", "COM preselect", "Type a frequency without the decimal point (1215 for 121.5) and ENTER, then press the active frequency on the left to swap.");
        d("F:TNAVP", "NAV preselect", "Type a frequency without the decimal point (1138), or a VOR identifier and the FMS finds its frequency. Then swap with the key on the left.");
        d("F:TADF", "ADF frequency", "Type the NDB frequency in kHz and ENTER.");
        d("F:TATC", "Transponder code", "Type the four-digit code (digits 0 to 7) and ENTER.");

        // ---- pages -----------------------------------------------------------------------------------
        d("P:" + CduBase.P_OFF, "The unit is off", "Press ON/OFF to start it.");
        d("P:" + CduBase.P_TEST, "Self test", "At power-up the FMS tests itself for a few seconds, then shows the INIT page.");
        d("P:" + CduBase.P_INIT, "Initialization page", "The first page after power-up. It shows the position the FMS will start from, the date and UTC, and the navigation database region and expiry. Check all of them, then ACCEPT. Nothing else works until you do.");
        d("P:" + CduBase.P_DATA, "Data pages", "Four pages. 1: menu of databases and interfaces. 2: navigation sensors and whether each is in use. 3: FMS position against GPS, with actual and required navigation performance (ANP/RNP). 4: date, time and software version.");
        d("P:" + CduBase.P_DATANAV, "Navigation database page", "Look up waypoints and review procedures, runways and airways. Shows the database expiry and region. Page 2 shows the second (inactive) database bank the real unit keeps for the next cycle.");
        d("P:" + CduBase.P_WPT, "Waypoint page", "Shows what the FMS found for an identifier: type, coordinates, name, and frequency or elevation. The title shows 1/2 when more than one waypoint shares the identifier; NEXT steps through them. Always check before you ACCEPT.");
        d("P:" + CduBase.P_REVIEW, "Database review", "Pick an airport, then a runway and procedure by reference number from the list on the left. The choices build up on the right.");
        d("P:" + CduBase.P_REVLEGS, "Procedure legs", "The legs of the selected procedure. Small text above a line shows how the leg is flown (a heading, or dashes for direct to the fix). An arrow before an altitude means at or above.");
        d("P:" + CduBase.P_AIRWAY, "Airway review", "Enter a waypoint, pick one of the airways through it, and see the airway's waypoints in order.");
        d("P:" + CduBase.P_PLT, "Pilot data page", "Menu of everything a pilot can define and store. WAYPOINT and ROUTE are simulated here.");
        d("P:" + CduBase.P_PLTWPT, "Pilot waypoint list", "Your stored waypoints. Type a number to open one or a new name to define one.");
        d("P:" + CduBase.P_PLTWPTID, "Pilot waypoint", "One stored waypoint: its coordinates and how it was defined. MODIFY and DELETE are offered unless it is in use.");
        d("P:" + CduBase.P_PLTRTES, "Pilot route list", "Your stored routes, named by first and last waypoint. Type a number to open one, or CREATE ROUTE.");
        d("P:" + CduBase.P_COPYRTE, "Copy route", "Choose a stored route by number. It replaces the active flight plan.");
        d("P:" + CduBase.P_DISK, "Disk menu", "Functions of the data transfer unit: database loading, saving pilot data, downloads. No disk in this trainer.");
        d("P:" + CduBase.P_FPL, "Flight plan page", "The active route, five lines to a page. Between lines, small text gives the course and distance of the leg. The TO waypoint is shown in magenta, pilot waypoints in cyan, gaps and NO LINKs in amber. Left keys place the cursor; right keys enter an altitude.");
        d("P:" + CduBase.P_ROUTE, "Route page", "A stored pilot route. It is edited exactly like the flight plan, and saved as you go. MENU gives the route menu.");
        d("P:" + CduBase.P_FPLMENU, "Flight plan / route menu", "Other views of the plan (compressed, clearance, distances, coordinates), the DEPART and ARRIVE pages, and storing or deleting.");
        d("P:" + CduBase.P_COMPR, "Compressed view", "The plan as identifiers only. The TO waypoint is magenta.");
        d("P:" + CduBase.P_CLEAR, "Clearance view", "The plan in clearance language, with procedures by name.");
        d("P:" + CduBase.P_W2D, "Waypoint to destination", "Distance and time from each waypoint to the destination.");
        d("P:" + CduBase.P_WDEFN, "Waypoint definition", "Coordinates of each waypoint in the plan.");
        d("P:" + CduBase.P_DEPART, "Departure page", "Choose runway, SID and transition by typing reference numbers. ENTER with nothing typed skips a step. Press the key beside an item on the right to change it. FPL returns to the flight plan.");
        d("P:" + CduBase.P_ARRIVE, "Arrival page", "Choose runway, STAR, transition, approach and transition by typing reference numbers. ENTER with nothing typed skips a step. A STAR and an approach are joined by *NO LINK* until you connect them.");
        d("P:" + CduBase.P_LIST, "List page", "Nearby database items to pick by number, nearest first, measured from the waypoint above the cursor. NEXT shows more.");
        d("P:" + CduBase.P_AWYTERM, "Airway termination", "Pick the waypoint where you leave the airway. Everything between is inserted into the plan.");
        d("P:" + CduBase.P_DEFWPT, "Define waypoint page", "Create a pilot waypoint three ways: radial and distance from a waypoint, the crossing of radials from two waypoints, or latitude and longitude (typed, or taken from present position). ACCEPT appears once the position is known.");
        d("P:" + CduBase.P_NAV, "Navigation pages", "NAV 1: FROM, TO and NEXT waypoints, course and distance, crosstrack (XTK), wind, ground speed and status. NAV 2: bearing, time to go, speeds, heading and track, altitude, destination distance and ETA. NAV 3: FMS position, accuracy and sensors in use.");
        d("P:" + CduBase.P_MNVR, "Maneuver page", "Holding patterns, PVOR and parallel offsets.");
        d("P:" + CduBase.P_HOLD, "Holding page", "Define the hold (fix, inbound course, turn direction, leg time), arm it, and later PROCEED out of it. The status line shows which part of the pattern the aircraft is flying. This trainer always enters the hold directly; the aircraft computes the proper entry.");
        d("P:" + CduBase.P_PVOR, "Pseudo-VOR page", "Choose a waypoint and the course to fly inbound to it. On ACCEPT the FMS intercepts and tracks that course.");
        d("P:" + CduBase.P_DTO, "Direct-to page", "The cursor is already on the entry field. The flight plan waypoints ahead are listed with their numbers. LEFT and RIGHT force the turn direction.");
        d("P:" + CduBase.P_VNAV, "Vertical navigation page", "Set a target altitude at a waypoint (with an optional distance offset). The page shows the distance and time to the top of a 3 degree descent and the vertical speed required from where you are now. Advisory only in this trainer: you fly the descent with ALT on the flight deck strip.");
        d("P:" + CduBase.P_FUEL, "Fuel pages", "FUEL 1: weights and fuel on board. FUEL 2: flow, fuel required to destination, fuel at destination, endurance and range. FUEL 3: flow per engine and specific range.");
        d("P:" + CduBase.P_PERF, "Performance page", "Air data and wind at a glance.");
        d("P:" + CduBase.P_TUNE, "Tune page", "Active frequencies on the left, preselects on the right.");
        d("P:" + CduBase.P_MSG, "Message page", "Messages from the FMS, newest first. Opening the page stops MSG flashing.");
        d("P:" + CduBase.P_PWR, "Display menu", "Brightness and power off.");

        // ---- flight deck strip -----------------------------------------------------------------------
        d("S_TO", "Take off", "Not part of the FMS. Puts the trainer's aircraft in the air on the departure runway heading so you can practise in flight. Needs a flight plan of at least two waypoints.");
        d("S_AP", "Autopilot mode", "Not part of the FMS. AP: FMS means the autopilot follows the FMS steering, as with NAV selected on the flight guidance panel. AP: HDG means it follows the heading bug and ignores the FMS, which keeps navigating and shows your crosstrack error.");
        d("S_HL", "Heading bug left", "Moves the autopilot heading bug 10 degrees left. Only steers the aircraft in AP: HDG.");
        d("S_HR", "Heading bug right", "Moves the autopilot heading bug 10 degrees right. Only steers the aircraft in AP: HDG.");
        d("S_AD", "Altitude select down", "Lowers the selected altitude by 500 ft. The aircraft climbs or descends to it. The FMS does not control altitude in this trainer, except on final approach.");
        d("S_AU", "Altitude select up", "Raises the selected altitude by 500 ft.");
        d("S_SPD", "Simulation speed", "Makes time pass faster: x1, x4, x16, x60. Use it on long legs; go back to x1 to work the unit.");
        d("S_PAUSE", "Pause", "Freezes the aircraft and the clock. The FMS still responds, so you can take your time with an entry.");
        d("S_MAP", "Map display", "Not part of the FMS unit: a simple navigation display like the one between the two units in the cockpit. Track up, aircraft at the bottom, flight plan in white, active leg and TO waypoint in magenta. The box at the top is the track; the range is at the bottom left.");
    }

    private Help() {}

    private static Card card(String title, String key) {
        String[] e = D.get(key);
        if (e == null) return null;
        return new Card(title, e[0], e[1]);
    }

    public static boolean has(String key) {
        return D.containsKey(key);
    }

    /** The explanation for whatever was held: a key code, a line select key, SCREEN or a flight deck control. */
    public static Card lookup(Cdu c, String code) {
        if (code.equals("SCREEN")) return page(c);
        if (code.startsWith("S_")) {
            Card k = card(code.equals("S_MAP") ? "MAP" : code.equals("S_TO") ? "T/O" : code.equals("S_AP") ? "AP" : code.equals("S_SPD") ? "SPEED"
                    : code.equals("S_PAUSE") ? "PAUSE" : code.startsWith("S_H") ? "HDG" : "ALT", code);
            return k;
        }
        if (code.length() == 2 && (code.charAt(0) == 'L' || code.charAt(0) == 'R') && code.charAt(1) >= '1' && code.charAt(1) <= '5') return lsk(c, code);
        if (code.length() == 1) {
            char ch = code.charAt(0);
            return card(code, ch >= '0' && ch <= '9' ? "K:DIGIT" : "K:LETTER");
        }
        String t = code.equals("ONOFF") ? "ON/OFF DIM" : code.equals("PM") ? "±" : code;
        return card(t, "K:" + code);
    }

    static Card page(Cdu c) {
        if (c.f.power == 0) return card("OFF", "P:" + CduBase.P_OFF);
        if (c.f.power == 1) return card("SELF TEST", "P:" + CduBase.P_TEST);
        c.render();
        String t = c.s.row(0).replace("MSG", "").trim();
        Card k = card(t.isEmpty() ? "PAGE" : t, "P:" + c.page);
        return k != null ? k : new Card(t, "This page", "No description for this page.");
    }

    static Card lsk(Cdu c, String code) {
        String name = code.charAt(1) + "" + code.charAt(0);
        if (c.f.power != 2) return new Card(name, D.get("K:LSK")[0], D.get("K:LSK")[1]);
        c.render();
        String key = null;
        boolean left = code.charAt(0) == 'L';
        int n = code.charAt(1) - '0';
        int p = c.page;
        boolean bound = c.act.containsKey(code) || c.sel.containsKey(code);
        if (p == CduBase.P_FPL || p == CduBase.P_ROUTE) {
            boolean curOn = c.cur != null && c.cur.startsWith("W");
            if (left) key = c.tip.containsKey(code) ? c.tip.get(code) : (bound ? "FPLLINE" : null);
            else if (curOn && n == 1 && bound) key = c.confirm.equals("DEL") ? "CNFM DEL" : "DEL";
            else if (curOn && n == 4 && bound) key = c.s.row(8).contains("CNCL") ? "CNCL OVFLY" : "OVFLY";
            else if (bound) key = "F:ALT";
        } else if (p == CduBase.P_LIST && !left) {
            key = n == 1 ? "LISTVOR" : n == 2 ? "AIRWAYS" : n == 3 && bound ? "GAP" : n == 5 ? "RTN" : null;
        } else if (p == CduBase.P_DEPART && !left && n >= 2 && n <= 4) {
            key = n == 2 ? "F:DEPRWY" : n == 3 ? "F:SID" : "F:SIDTRANS";
        } else if (p == CduBase.P_ARRIVE && !left && n >= 2 && n <= 4) {
            key = n == 2 ? "F:ARRRWY" : n == 3 ? "F:STAR" : "F:APPR";
        } else if (p == CduBase.P_PLTRTES && !left && n <= 3) {
            key = n == 3 ? "CREATE ROUTE" : "F:RSEL";
        } else if (p == CduBase.P_NAV && !left && n == 3 && bound) {
            key = c.f.intercept ? "INTCPT ARMD" : "INTERCEPT";
        } else if (p == CduBase.P_NAV && !left && n == 4 && bound) {
            key = c.f.appr == 0 ? "ARM APPR" : c.f.appr == 1 ? "ACT APPR" : "MISSD APPR";
        } else if (p == CduBase.P_HOLD && left && n == 2) {
            key = "TURN DIR";
        } else if (p == CduBase.P_DTO && left && (n == 3 || n == 4)) {
            key = n == 3 ? "DTO LEFT" : "DTO RIGHT";
        } else if (p == CduBase.P_TUNE && left && n <= 2) {
            key = n == 1 ? "COM SWAP" : "NAV SWAP";
        } else if (p == CduBase.P_DEFWPT && !left && (n == 3 || n == 4)) {
            key = "PPOS";
        } else if (p == CduBase.P_DEFWPT && !left && n == 2) {
            key = "F:DLAT";
        } else if (p == CduBase.P_DEFWPT && left && n == 3) {
            key = "F:DRAD";
        } else if (p == CduBase.P_DEFWPT && left && n == 4) {
            key = "F:DWPT2";
        } else if (p == CduBase.P_INIT && !left && n <= 2) {
            key = n == 1 ? "DATE" : "UTC";
        }
        if (key == null) key = c.tip.get(code);
        if (key != null && p == CduBase.P_PLTWPTID && key.equals("CONFIRM DEL")) key = "CONFIRM DEL";
        if (key != null && !D.containsKey(key) && (key.endsWith(" LEGS"))) key = key.trim();
        String shown = key == null ? "" : key.startsWith("F:") ? D.containsKey(key) ? D.get(key)[0].toUpperCase(java.util.Locale.US) : "" : key;
        if (key == null || !D.containsKey(key)) {
            return bound ? new Card(name, D.get("K:LSK")[0], D.get("K:LSK")[1]) : new Card(name, D.get("K:EMPTY")[0], D.get("K:EMPTY")[1]);
        }
        String title = key.startsWith("F:") || key.equals("FPLLINE") || key.equals("LISTVOR") || key.equals("TURN DIR") || key.startsWith("DTO ")
                || key.equals("COM SWAP") || key.equals("NAV SWAP") || key.equals("PPOS") || key.equals("DATE") || key.equals("UTC")
                ? name : name + "  " + shown;
        return new Card(title, D.get(key)[0], D.get(key)[1]);
    }

    /** The overview article: heading, then paragraphs. */
    public static final String[][] OVERVIEW = {
            {"What an FMS is",
                    "A flight management system is the aircraft's navigation computer. It knows where the aircraft is, holds the route you intend to fly, and continuously works out how to steer along it. It sends that steering to the autopilot and flight director and draws the route on the cockpit displays.",
                    "It replaces a great deal of manual work: tuning and identifying navaids leg by leg, working out courses, distances, times and fuel, and flying procedures from the chart by hand."},
            {"This unit",
                    "This trainer is modelled on the Universal Avionics UNS-1 family with software version (SCN) 1000/1100: the UNS-1Ew, 1Espw, 1Fw and 1Lw. The UNS-1Ew, the one in the Dash 8 photos, is a single box in the pedestal that contains the 5-inch control display unit, the navigation computer and a GPS/SBAS receiver. The 1Fw and 1Lw put the computer in a separate box behind the panel.",
                    "A Dash 8 normally carries two, one for each pilot. Each computes its own position from its own sensors and they compare with each other. There is no master and slave: flight plan, initialization and fuel data are copied across with a crossfill when the crew chooses."},
            {"The parts of the system",
                    "Control display unit (CDU): the screen and keyboard you see here. Eleven lines of 24 characters, five line select keys on each side, function keys, and an alphabetic keyboard.",
                    "Navigation computer unit (NCU): does the computing and holds the databases.",
                    "Data transfer unit (DTU): a disk drive in the cockpit used to load the navigation database and to save and load pilot data.",
                    "Sensors and interfaces: GPS, DME, VOR, air data computer, heading source, fuel flow, and outputs to the autopilot, flight instruments, radar or map display and terrain warning system."},
            {"How it knows where it is",
                    "The FMS blends every sensor it has into one best computed position. GPS with SBAS (WAAS) is the main one. It can also use scanning DME (ranges from several stations at once), VOR, inertial reference systems where fitted, and in older installations Loran and Doppler. Air data gives true airspeed and altitude, from which it computes wind.",
                    "Sensors are selected and deselected automatically at certain moments: for example DME and VOR are not used on the ground, and the choice changes when an approach is armed. It reports its estimated accuracy (ANP) against the accuracy required for the phase of flight (RNP)."},
            {"The databases",
                    "Navigation database: supplied by Jeppesen and replaced every 28 days from disk. The worldwide version holds over 100,000 waypoints, navaids and airports and over 12,000 SIDs, STARs and approaches, plus high and low airways and runway data. It cannot be edited. Checking that it is current is the pilot's job at every power-up.",
                    "Pilot database: what you define and the unit keeps: up to 200 waypoints, 200 routes of up to 98 legs each, and 100 each of approaches, runways, airports and alignment points, plus pilot-defined SIDs and STARs.",
                    "Company database: routes and waypoints prepared by the operator and loaded into every aircraft.",
                    "Performance database: on some aircraft types, take-off and landing speeds and engine settings from the flight manual."},
            {"What you do with it",
                    "Before flight: power up, check and accept position, date, time and database; build the flight plan from waypoints, airways and stored routes; add the departure runway and SID; add the arrival and approach if known; enter weights and confirm fuel on board.",
                    "In flight: monitor the NAV page; go direct-to when cleared; fly headings and intercepts; offset from track; hold; plan descents with VNAV; tune radios; change the arrival and approach as the clearance changes; arm and fly the approach; fly the missed approach.",
                    "Throughout: the flight plan can be edited at any time, and the MSG key tells you when the FMS needs attention."},
            {"Lateral navigation",
                    "The FMS flies leg by leg between a FROM and a TO waypoint and normally turns early at each waypoint so as to roll out on the next leg (fly-by). Waypoints can be marked fly-over. Procedures add legs that are not waypoint to waypoint, such as \"heading 185 until 1300 ft\".",
                    "Maneuvers available on top of the plan: direct-to, commanded heading with intercept, selected crosstrack (parallel offset), holding patterns, and PVOR (a chosen course to any waypoint)."},
            {"Vertical navigation",
                    "VNAV computes a descent path to an altitude at a waypoint and shows top of descent and the vertical speed required. On the real unit, with the right autopilot interface, it provides vertical deviation and can be coupled; in this trainer it is advisory."},
            {"Approaches",
                    "The real unit can fly or assist ILS, localizer, back course, VOR, NDB, TACAN, GPS and RNAV (including SBAS approaches with vertical guidance in dual installations), each with its own rules for arming and sensor use. Within 50 nm of the destination the approach is armed, then becomes active for the final segment. A missed approach is part of the loaded procedure and is started by the pilot.",
                    "This trainer has RNAV approaches only."},
            {"Fuel management",
                    "The FMS has no fuel quantity probe. It starts from the fuel on board that the pilot enters and subtracts measured fuel flow. From that it predicts fuel at destination, reserve, endurance and range. Wrong figure in, wrong predictions out."},
            {"Its limits",
                    "The FMS flies what is entered, not what was meant. A wrong waypoint with the right name, a database out of date, a forgotten *NO LINK* or an unconfirmed fuel figure are all the crew's to catch. That is why the unit shows you every waypoint before using it, and why checking the plan against the clearance is a standard step.",
                    "It is also not a substitute for raw data: procedures still require the right navaids to be monitored where the rules say so."},
            {"What this trainer changes",
                    "The keyboard, page structure and entry logic follow the Universal reference guide. The pages used in flight (NAV, DTO, holding, VNAV, FUEL, TUNE) are reconstructed and will differ in detail from the aircraft.",
                    "Airports, runways, VORs and NDBs are real. Airways (V9xx), intersections, SIDs, STARs and approaches are invented, because the real ones are not free to distribute.",
                    "Not simulated: disk functions, company data, pilot-defined procedures, crossfill, datalink, non-RNAV approaches, search patterns, and take-off and landing performance. Press and hold any of those prompts to read what the real function does.",
                    "NOT FOR NAVIGATION. Learn the real unit from the operator's manual and your company's training."},
            {"Getting help in the trainer",
                    "Press and hold any key, any line select key, the screen itself, or any control on the flight deck strip. A card opens with its full name, what it does and what it is used for. Tap anywhere to close it."},
    };
}
