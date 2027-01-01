package Graphwar;

/** The Graphwar Bots by Onion Das / Science Loop, rebuilt from his descriptions. */
enum BotKind
{
	TRICKSHOT("Trickshot Bot"), EVOLUTION("Evolution Bot"), PARAMETRIC("Parametric Bot"), ZIGZAG("ZigZag Bot"),
	GRADIENT("Gradient Bot"), NEURAL("Neural Bot"), GIBBS("Gibbs Bot"), ANN("Ann Bot"), SWARM("Swarm Bot"),
	PEACE("Peace Bot"), LOCUS("Locus Bot"), IRRATIONAL("Irrational Bot"), GAMETHEORY("GameTheory Bot"),
	BEAM("Beam Bot"), DOT("Dot Bot"), FLY("Fly Bot"), POLEZERO("Pole-Zero Bot"), DRAW("Draw Bot"),
	INEQUALITY("Inequality Bot"), WEB("Web Bot"), PARRY("Parry Bot"), BILL("Bill Bot"), THREE_D("3D Bot"),
	FUSION("Fusion Bot"), MANIFOLD("Manifold Bot"), FOUR_D("4D Bot"), FRACTAL("Fractal Bot"), TIME("Time Bot");

	final String title;
	BotKind(String title) { this.title = title; }
	public String toString() { return title; }

	Brain brain()
	{
		switch(this)
		{
			case TRICKSHOT: return new Brains.Trickshot();
			case EVOLUTION: return new Brains.Evolution();
			case PARAMETRIC: return new Brains.Parametric();
			case ZIGZAG: return new Brains.ZigZag();
			case GRADIENT: return new Brains.Gradient();
			case NEURAL: return new Brains.Neural();
			case GIBBS: return new Brains.Gibbs();
			case ANN: return new Brains.Annealing();
			case SWARM: return new Brains.Swarm();
			case PEACE: return new Brains.Peace();
			case LOCUS: return new MoreBrains.Locus();
			case IRRATIONAL: return new Brains.Irrational();
			case GAMETHEORY: return new Brains.GameTheory();
			case BEAM: return new Brains.Beam();
			case DOT: return new MoreBrains.Dot(false);
			case FLY: return new Brains.Fly();
			case POLEZERO: return new Brains.PoleZero();
			case DRAW: return new MoreBrains.Draw();
			case INEQUALITY: return new MoreBrains.Inequality();
			case WEB: return new MoreBrains.Web();
			case PARRY: return new MoreBrains.Parry();
			case BILL: return new MoreBrains.Bill();
			case THREE_D: return new MoreBrains.Space(false);
			case FUSION: return new MoreBrains.Dot(true);
			case MANIFOLD: return new MoreBrains.Manifold();
			case FOUR_D: return new MoreBrains.Space(true);
			case FRACTAL: return new MoreBrains.Fractal();
			default: return new MoreBrains.Time();
		}
	}
}
