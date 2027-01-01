package Graphwar;

import GraphServer.Constants;

/** A computer player driven by one of the Graphwar Bots instead of the original genetic algorithm. */
public class BotPlayer extends ComputerPlayer
{
	private static final long MIN_TURN = 1800;

	private final Graphwar graphwar;
	private final BotKind kind;
	private final int level;
	private volatile int turn;			// goes up every time a thought is started or cancelled
	private volatile Brain brain;
	private volatile double angle;

	BotPlayer(String name, int playerID, int team, boolean localPlayer, int numSoldiers, boolean ready, int level, BotKind kind, Graphwar graphwar)
	{
		super(name, playerID, team, localPlayer, numSoldiers, ready, 1, graphwar);
		this.graphwar = graphwar;
		this.kind = kind;
		this.level = level;
	}

	public double getAngle() { return angle; }

	public void thinkFunction()
	{
		final int t = ++turn;
		Thread th = new Thread(new Runnable() { public void run() { play(t); } }, kind.title);
		th.setDaemon(true);
		th.start();
	}

	public void stopThinkFunction()
	{
		turn++;
		Brain b = brain;
		if(b != null) b.stopped = true;
	}

	private boolean mine(int t)
	{
		GameData g = graphwar.getGameData();
		return t == turn && g.getGameState() == Constants.GAME && g.getCurrentTurnPlayer() == this;
	}

	private void play(int t)
	{
		long start = System.currentTimeMillis();
		try
		{
			Thread.sleep(300);		// let the previous turn finish on this side
			if(!mine(t)) return;
			String shot = null;
			Brain b = kind.brain();
			brain = b;
			try
			{
				b.think(graphwar.getGameData().snapshot(), level, level > 9000 ? 20000 : 1500+50*Math.min(150, Math.max(0, level)));
				shot = b.best;
				angle = b.bestAngle;
			}
			catch(Throwable e) { e.printStackTrace(); }
			if(shot == null) shot = "(-300)*x";
			long left = start+MIN_TURN-System.currentTimeMillis();
			if(left > 0) Thread.sleep(left);
			if(!mine(t)) return;
			graphwar.getGameData().setAngle(angle);
			graphwar.getGameData().sendFunction(shot);
		}
		catch(InterruptedException e) { }
	}
}
