package Graphwar;

import java.util.ArrayList;
import java.util.List;

import GraphServer.Constants;

/**
 * Frozen picture of a match, seen from the soldier whose turn it is. Coordinates are in the "forward" frame:
 * the shooter always fires towards +x, as in the original game. Used by the special shots and by the bots.
 */
final class World
{
	static final int W = Constants.PLANE_LENGTH, H = Constants.PLANE_HEIGHT;
	static final double G = (double)Constants.PLANE_GAME_LENGTH/W;		// board units per pixel
	static final double R = ((double)(Constants.PLANE_GAME_LENGTH*Constants.SOLDIER_RADIUS))/W;
	static final double XMAX = Constants.PLANE_GAME_LENGTH/2.0, YMAX = H*G/2;

	static final class Unit
	{
		Soldier soldier;
		int player, index, team;
		double x, y;
		boolean alive, shield;
	}

	static final class Kill
	{
		Soldier victim, killer;
		int turn;
		Kill(Soldier victim, Soldier killer, int turn) { this.victim = victim; this.killer = killer; this.turn = turn; }
	}

	/** What happened in earlier turns, for shots that travel in time. */
	static final class History
	{
		final List<Kill> kills = new ArrayList<Kill>();
		final List<java.util.Map<Soldier,int[]>> turns = new ArrayList<java.util.Map<Soldier,int[]>>();	// alive soldiers
		final List<java.util.BitSet> terrain = new ArrayList<java.util.BitSet>();		// rocks at the start of each turn
		int lastDeathTurn = 1;

		void startTurn(List<Player> players, boolean[] rock)
		{
			java.util.BitSet b = new java.util.BitSet(rock.length);
			for(int i=0; i<rock.length; i++) if(rock[i]) b.set(i);
			terrain.add(b);
			java.util.Map<Soldier,int[]> m = new java.util.IdentityHashMap<Soldier,int[]>();
			for(Player p : players)
				for(int i=0; i<p.getNumSoldiers(); i++)
					if(p.getSoldiers()[i].isAlive()) m.put(p.getSoldiers()[i], new int[]{p.getSoldiers()[i].getX(), p.getSoldiers()[i].getY()});
			turns.add(m);
		}
	}

	final boolean[] rock;
	final Unit[] units;
	Unit me;
	final boolean inv;
	final int turn, mode;
	final History history;
	private final boolean[][] pastRock;
	private float[] sdf;

	World(Obstacle obstacle, List<Player> players, int current, int mode, History history)
	{
		this(obstacle.toMask(), players, current, mode, history);
	}

	World(boolean[] rock, List<Player> players, int current, int mode, History history)
	{
		this.rock = rock;
		this.mode = mode;
		this.history = history;
		this.turn = Math.max(1, history.turns.size());
		this.pastRock = new boolean[turn+1][];
		Player shooter = players.get(current);
		inv = shooter.getTeam() == Constants.TEAM2;
		List<Unit> list = new ArrayList<Unit>();
		Unit mine = null;
		for(int p=0; p<players.size(); p++)
		{
			Player pl = players.get(p);
			for(int i=0; i<pl.getNumSoldiers(); i++)
			{
				Unit u = new Unit();
				u.soldier = pl.getSoldiers()[i];
				u.player = p; u.index = i; u.team = pl.getTeam();
				u.alive = u.soldier.isAlive();
				u.shield = u.alive && u.soldier.hasShield();
				u.x = toX(u.soldier.getX()); u.y = toY(u.soldier.getY());
				list.add(u);
				if(p == current && i == pl.getCurrentTurnSoldierIndex()) mine = u;
			}
		}
		units = list.toArray(new Unit[0]);
		me = mine;
	}

	/** The same picture, but read as another game mode. */
	World inMode(int m) { return new World(this, m); }

	/** The same picture without parry fields, for bots that do not know about them. */
	World unaware()
	{
		World w = new World(this, mode);
		for(int i=0; i<units.length; i++)
		{
			Unit u = units[i], c = new Unit();
			c.soldier = u.soldier; c.player = u.player; c.index = u.index; c.team = u.team; c.x = u.x; c.y = u.y; c.alive = u.alive;
			w.units[i] = c;
			if(u == me) w.me = c;
		}
		return w;
	}

	private World(World o, int mode)
	{
		rock = o.rock; units = o.units.clone(); me = o.me; inv = o.inv; turn = o.turn; history = o.history; pastRock = o.pastRock; sdf = o.sdf;
		this.mode = mode;
	}

	double toX(double px) { return Constants.PLANE_GAME_LENGTH*((inv ? W-px : px) - W/2)/W; }
	double toY(double py) { return Constants.PLANE_GAME_LENGTH*(H/2 - py)/W; }
	double px(double x) { double p = x/G + W/2; return inv ? W-p : p; }
	double py(double y) { return -y/G + H/2; }

	static boolean inside(double x, double y) { return Math.abs(x) < XMAX && Math.abs(y) < YMAX; }

	boolean blocked(double x, double y) { return blocked(rock, x, y); }

	boolean blocked(boolean[] mask, double x, double y)
	{
		int i = (int)px(x), j = (int)py(y);
		if(!(i >= 0 && i < W && j >= 0 && j < H)) return true;
		return mask[j*W+i];
	}

	/** The rocks as they were in an earlier turn, before later craters. */
	boolean[] rockAt(int t)
	{
		if(t >= turn || t < 1) return rock;
		if(pastRock[t] == null)
		{
			boolean[] m = new boolean[W*H];
			java.util.BitSet b = history.terrain.get(t-1);
			for(int i=b.nextSetBit(0); i>=0; i=b.nextSetBit(i+1)) m[i] = true;
			pastRock[t] = m;
		}
		return pastRock[t];
	}

	boolean enemyShields()
	{
		for(Unit u : units) if(u.shield && u.team != me.team) return true;
		return false;
	}

	/** Distance to the nearest rock in board units (negative side is clamped to 0). */
	double clearance(double x, double y)
	{
		if(sdf == null) buildSdf();
		int i = (int)px(x), j = (int)py(y);
		if(!(i >= 0 && i < W && j >= 0 && j < H)) return 0;
		return sdf[j*W+i]*G;
	}

	private void buildSdf()
	{
		float[] d = new float[W*H];
		for(int i=0; i<d.length; i++) d[i] = rock[i] ? 0 : 1e6f;
		float s = 1.4142f;
		for(int y=0; y<H; y++) for(int x=0; x<W; x++)
		{
			int i = y*W+x; float v = d[i];
			if(x > 0) v = Math.min(v, d[i-1]+1);
			if(y > 0) { v = Math.min(v, d[i-W]+1); if(x > 0) v = Math.min(v, d[i-W-1]+s); if(x < W-1) v = Math.min(v, d[i-W+1]+s); }
			d[i] = v;
		}
		for(int y=H-1; y>=0; y--) for(int x=W-1; x>=0; x--)
		{
			int i = y*W+x; float v = d[i];
			if(x < W-1) v = Math.min(v, d[i+1]+1);
			if(y < H-1) { v = Math.min(v, d[i+W]+1); if(x > 0) v = Math.min(v, d[i+W-1]+s); if(x < W-1) v = Math.min(v, d[i+W+1]+s); }
			d[i] = v;
		}
		sdf = d;
	}
}
