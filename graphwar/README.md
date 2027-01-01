# Graphwar with the Graphwar Bots

[Graphwar](https://github.com/catabriga/graphwar) by Lucas Catabriga Rocha, plus 28 computer players modelled on the
Graphwar Bots by Onion Das. They are rebuilt from his public descriptions and the old fan wiki, not from his code.

- Play: `java -jar graphwar.jar` (Java 8 or newer)
- Build: `./build.sh`

In a room, press **Add Computer Player** and choose a bot above the name field. *Classic AI* is the original computer player.
Level sets how long a bot searches and how many enemies it aims for at once. 9001 or more removes the limits.

**Multiplayer: everybody in the room needs this jar.** Each computer works out the shots itself, and the original game does
not know most of these.

## The bots

| Bot | How it plays |
|---|---|
| Trickshot | Multi-objective genetic algorithm: hits, wiggles, distance and close skims |
| Evolution | NEAT: evolves small equation networks |
| Parametric | Evolves x(t) and y(t) separately, can turn back in mid-air |
| ZigZag | Picks the best of many random lightning bolts |
| Gradient | Gradient descent: pushes a curve out of the rocks |
| Neural | Trains a small neural network every turn, with the enemies as data |
| Gibbs | Staircases made of a few Fourier harmonics |
| Ann | Simulated annealing with reheats |
| Swarm | Particle swarm with flocking rules |
| Peace | Shoots the dirt until it is the last one on its team, then one zigzag through everybody |
| Locus | Circles, ellipses and lemniscates |
| Irrational | Every number is made of pi, e, phi, silver, rho, psi, tau, zeta, gamma, delta or omega |
| GameTheory | Simple graphs, chosen by solving a payoff matrix. The only bot that sees parry fields |
| Beam | High-frequency carrier wave with amplitude and frequency modulation |
| Dot | Separate dots that hop over rocks |
| Fly | Small spiking network inspired by the fruit fly's escape reflex (not the real connectome) |
| Pole-Zero | Places the poles and zeros of a rational function |
| Draw | Draws hearts, stars, flowers and spirals through a target (a guess: no description of it was found) |
| Inequality | Shades a region under 4% of the board that touches no rock |
| Web | Steiner tree: a branching network with 120 degree junctions |
| Parry | Never attacks. Its fields throw shots back; on its turn it recharges one |
| Bill | Rolls like a cue ball. Whoever rolls into a rock is out, Bill included |
| 3D | Flies over the rocks |
| Fusion | 3D and Dot together |
| Manifold | Fires a straight line on a bent board |
| 4D | Steps around the rocks along w |
| Fractal | Fires a simple wave on a board folded into a fractal |
| Time | Hits people in an earlier turn. Whoever they shot after that comes back |

Keep "Parry Bot" at the start of Parry's name, since that is how every computer knows who has fields. A match with nothing but
Parry Bots never ends.

## Equations you can type yourself

These work in every game mode, next to the normal ones:

| Type | Meaning |
|---|---|
| `x(t)=3*t; y(t)=sin(t)` | Parametric, t from 0 to 10. Add `; z(t)=..` to fly over rocks and `; w(t)=..` for 4D |
| `x(n)=2*n; y(n)=sin(n)` | Separate dots, n = 0, 1, 2, ... |
| `x^2+y^2=100` | The level curve through your soldier |
| `(y-x)^2<1` | A region. It must contain you, stay under 4% of the board and touch no rock |
| `web: 0,0>5,2; 5,2>9,0` | A network that starts at your soldier |
| `trefoil(3,0.2): y=x/2` | A bent board: mobius, torus, klein, gyroid or trefoil (size, frequency) |
| `menger(3): y=sin(x)` | A folded board: menger, mandelbox or mandelbulb (1 to 5 folds) |
| `y=x/2; tau=2` | Lands in turn 2. The turn number is at the bottom left of the board |
| `roll(0.5,1)` | You roll: angle in radians, power from 0 to 1 |
| `parry` | Recharges your soldier's parry field |

The named constants phi, silver, rho, psi, tau, zeta, gamma, delta and omega work in every equation.

## Licence

GPL-3.0, like the original (see `COPYING`). The original readme is in `readme-original.md`. The files in `src/GraphServer` match the
newer server in the released jar, recovered by decompiling it.
