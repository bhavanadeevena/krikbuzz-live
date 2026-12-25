
import React, { useEffect, useRef, useState } from 'react';

// const API = 'http://localhost:8080';
const API = 'https://krikbuzz-live-production-077b7279.up.railway.app';

const WS = 'wss://krikbuzz-live-production-077b7279.up.railway.app';

function readSavedUser() {
    try {
        return JSON.parse(localStorage.getItem('krikbuzzUser') || 'null');
    } catch {
        return null;
    }
}

function isMatchCompleted(matchBalls) {
    const firstBalls = matchBalls.filter(
        b => b.innings === 1 && b.legal
    );

    const secondBalls = matchBalls.filter(
        b => b.innings === 2 && b.legal
    );

    if (!firstBalls.length || !secondBalls.length) {
        return false;
    }

    const firstLast = firstBalls[firstBalls.length - 1];
    const secondLast = secondBalls[secondBalls.length - 1];

    const target = firstLast.totalRuns + 1;

    return (
        secondLast.totalRuns >= target ||
        secondLast.wickets >= 10 ||
        secondBalls.length >= 120
    );
}

export default function App() {
    const [balls, setBalls] = useState([]);
    const [token, setToken] = useState(
        () => localStorage.getItem('token') || ''
    );
    const [user, setUser] = useState(readSavedUser);

    const [email, setEmail] = useState('');
    const [password, setPassword] = useState('');
    const [name, setName] = useState('Fan');

    const [question, setQuestion] = useState(
        'What is the current score?'
    );
    const [answer, setAnswer] = useState('');
    const [chat, setChat] = useState('');

    const [notice, setNotice] = useState('Loading match data…');

    const [authLoading, setAuthLoading] = useState(false);
    const [chatLoading, setChatLoading] = useState(false);
    const [askLoading, setAskLoading] = useState(false);
    const [predictionLoading, setPredictionLoading] = useState(false);

    const [matchId, setMatchId] = useState('demo');

    const ballsRef = useRef([]);
    const completedRef = useRef(false);

    // --------------------------------
    // Current match and scoreboard data
    // --------------------------------

    const last = balls.length
        ? balls[balls.length - 1]
        : null;

    const currentInnings = last?.innings || 1;

    const firstInningsBalls = balls.filter(
        b => b.innings === 1 && b.legal
    );

    const secondInningsBalls = balls.filter(
        b => b.innings === 2 && b.legal
    );

    const currentInningsBalls = currentInnings === 1
        ? firstInningsBalls
        : secondInningsBalls;

    const currentLegal = currentInningsBalls.length;

    const currentRuns = last?.totalRuns ?? 0;
    const currentWickets = last?.wickets ?? 0;

    const overs = `${Math.floor(currentLegal / 6)}.${currentLegal % 6}`;

    const runRate = currentLegal
        ? (currentRuns / (currentLegal / 6)).toFixed(2)
        : '0.00';

    const firstLast = firstInningsBalls.length
        ? firstInningsBalls[firstInningsBalls.length - 1]
        : null;

    const secondLast = secondInningsBalls.length
        ? secondInningsBalls[secondInningsBalls.length - 1]
        : null;

    const firstScore = firstLast?.totalRuns ?? 0;
    const firstWickets = firstLast?.wickets ?? 0;

    const secondScore = secondLast?.totalRuns ?? 0;
    const secondWickets = secondLast?.wickets ?? 0;

    const target = firstScore + 1;

    const runsRequired = Math.max(
        0,
        target - secondScore
    );

    const ballsRemaining = Math.max(
        0,
        120 - secondInningsBalls.length
    );

    const firstInningsComplete = Boolean(firstLast) && (
        firstWickets >= 10 ||
        firstInningsBalls.length >= 120
    );

    const secondInningsComplete = isMatchCompleted(balls);

    let matchStatus = 'LIVE';

    if (secondInningsComplete) {
        matchStatus = 'MATCH COMPLETE';
    } else if (
        firstInningsComplete &&
        currentInnings === 1
    ) {
        matchStatus = 'INNINGS BREAK';
    }

    let result = '';

    if (secondInningsComplete) {
        if (secondScore >= target) {
            result = `World XI won by ${10 - secondWickets} wickets.`;
        } else if (secondScore === firstScore) {
            result = 'Match tied.';
        } else {
            result = `IND Demo won by ${firstScore - secondScore} runs.`;
        }
    }

    // --------------------------------
    // Common API request function
    // --------------------------------

    async function request(path, options = {}, authToken = token) {
        const response = await fetch(`${API}${path}`, {
            ...options,
            headers: {
                ...(options.body
                    ? { 'Content-Type': 'application/json' }
                    : {}),
                ...(authToken
                    ? { Authorization: `Bearer ${authToken}` }
                    : {}),
                ...(options.headers || {})
            }
        });

        const raw = await response.text();

        let data = {};

        if (raw) {
            try {
                data = JSON.parse(raw);
            } catch {
                data = { message: raw };
            }
        }

        if (!response.ok) {
            throw new Error(
                data.message ||
                data.error ||
                `Request failed (${response.status})`
            );
        }

        return data;
    }

    // --------------------------------
    // Automatically detect current match
    // --------------------------------

    useEffect(() => {
        let active = true;

        async function checkCurrentMatch() {
            try {
                const data = await request(
                    '/api/matches/current',
                    {},
                    ''
                );

                if (active && data.id) {
                    setMatchId(previous =>
                        previous === data.id
                            ? previous
                            : data.id
                    );
                }
            } catch (error) {
                console.error(
                    'Unable to check current match:',
                    error
                );
            }
        }

        checkCurrentMatch();

        const timer = setInterval(
            checkCurrentMatch,
            2000
        );

        return () => {
            active = false;
            clearInterval(timer);
        };
    }, []);

    // --------------------------------
    // Load balls and connect WebSocket
    // --------------------------------

    useEffect(() => {
        let active = true;
        let socket = null;
        let reconnectTimer = null;
        let retryDelay = 2000;

        ballsRef.current = [];
        completedRef.current = false;

        setBalls([]);
        setAnswer('');

        setNotice(`Loading ${matchId}...`);

        function connect() {
            if (!active || completedRef.current) {
                return;
            }

           const ws = new WebSocket(
    `${WS}/ws?matchId=${encodeURIComponent(matchId)}`
);
            socket = ws;

            ws.onopen = () => {
                retryDelay = 2000;

                if (!completedRef.current) {
                    setNotice(
                        `LIVE · Connected to ${matchId}`
                    );
                }
            };

            ws.onmessage = event => {
                try {
                    const message = JSON.parse(event.data);

                    if (
                        message.type !== 'ball' ||
                        !message.ball
                    ) {
                        return;
                    }

                    if (completedRef.current) {
                        return;
                    }

                    const incomingBall = message.ball;

                    if (incomingBall.matchId !== matchId) {
                        return;
                    }

                    const exists = ballsRef.current.some(
                        ball => ball.seq === incomingBall.seq
                    );

                    if (exists) {
                        return;
                    }

                    const updatedBalls = [
                        ...ballsRef.current,
                        incomingBall
                    ].sort((a, b) => a.seq - b.seq);

                    ballsRef.current = updatedBalls;

                    setBalls(updatedBalls);

                    if (isMatchCompleted(updatedBalls)) {
                        completedRef.current = true;

                        setNotice(
                            `${matchId} completed. Waiting for the next match...`
                        );

                        ws.onclose = null;
                        ws.close();
                    }

                } catch (error) {
                    console.error(
                        'Invalid WebSocket message:',
                        error
                    );
                }
            };

            ws.onclose = () => {
                if (!active || completedRef.current) {
                    return;
                }

                setNotice(
                    'Connection lost · Reconnecting...'
                );

                reconnectTimer = setTimeout(() => {
                    retryDelay = Math.min(
                        retryDelay * 2,
                        15000
                    );

                    connect();
                }, retryDelay);
            };

            ws.onerror = () => {
                ws.close();
            };
        }

        async function loadBalls() {
            try {
                const data = await request(
                    `/api/matches/${encodeURIComponent(matchId)}/balls?since=0`,
                    {},
                    ''
                );

                if (!active) {
                    return;
                }

                const loadedBalls = Array.isArray(data.balls)
                    ? [...data.balls].sort(
                        (a, b) => a.seq - b.seq
                    )
                    : [];

                ballsRef.current = loadedBalls;

                setBalls(loadedBalls);

                if (isMatchCompleted(loadedBalls)) {
                    completedRef.current = true;

                    setNotice(
                        `${matchId} completed. Waiting for the next match...`
                    );

                    return;
                }

                completedRef.current = false;

                setNotice(`LIVE · ${matchId} loaded`);

                connect();

            } catch (error) {
                if (active) {
                    setNotice(
                        'Backend unavailable. Start Spring Boot first.'
                    );

                    console.error(
                        'Unable to load match balls:',
                        error
                    );
                }
            }
        }

        loadBalls();

        return () => {
            active = false;

            if (reconnectTimer) {
                clearTimeout(reconnectTimer);
            }

            if (socket) {
                socket.onclose = null;
                socket.close();
            }
        };
    }, [matchId]);

    // --------------------------------
    // Signup and login
    // --------------------------------

    async function auth(path) {
        if (!email.trim() || !password) {
            setNotice(
                'Please enter your email and password.'
            );
            return;
        }

        if (path.endsWith('/signup') && !name.trim()) {
            setNotice(
                'Please enter your name to create an account.'
            );
            return;
        }

        if (
            path.endsWith('/signup') &&
            password.length < 8
        ) {
            setNotice(
                'Password must contain at least 8 characters.'
            );
            return;
        }

        setAuthLoading(true);

        try {
            const payload = path.endsWith('/signup')
                ? {
                    name: name.trim(),
                    email: email.trim(),
                    password
                }
                : {
                    email: email.trim(),
                    password
                };

            const data = await request(
                path,
                {
                    method: 'POST',
                    body: JSON.stringify(payload)
                },
                ''
            );

            if (!data.token || !data.user) {
                throw new Error(
                    'The server response did not include a token and user.'
                );
            }

            localStorage.setItem('token', data.token);

            localStorage.setItem(
                'krikbuzzUser',
                JSON.stringify(data.user)
            );

            setToken(data.token);
            setUser(data.user);
            setPassword('');

            setNotice(`Signed in as ${data.user.name}`);

        } catch (error) {
            setNotice(error.message);
        } finally {
            setAuthLoading(false);
        }
    }

    function logout() {
        localStorage.removeItem('token');
        localStorage.removeItem('krikbuzzUser');

        setToken('');
        setUser(null);

        setNotice('You have been logged out.');
    }

    // --------------------------------
    // Ask the current match
    // --------------------------------

    async function ask() {
        if (!question.trim()) {
            setAnswer('Please enter a question first.');
            return;
        }

        setAskLoading(true);

        try {
            const data = await request(
                `/api/matches/${encodeURIComponent(matchId)}/ask`,
                {
                    method: 'POST',
                    body: JSON.stringify({
                        question: question.trim()
                    })
                },
                ''
            );

            setAnswer(
                data.answer ||
                'The server did not return an answer.'
            );

        } catch (error) {
            setAnswer(error.message);
        } finally {
            setAskLoading(false);
        }
    }

    // --------------------------------
    // Fan chat for current match
    // --------------------------------

    async function sendChat() {
        if (!token) {
            setNotice(
                'Please log in before sending a chat message.'
            );
            return;
        }

        if (!chat.trim()) {
            return;
        }

        setChatLoading(true);

        try {
            await request(
                `/api/matches/${encodeURIComponent(matchId)}/chat`,
                {
                    method: 'POST',
                    body: JSON.stringify({
                        text: chat.trim()
                    })
                }
            );

            setChat('');

            setNotice('Message sent successfully.');

        } catch (error) {
            setNotice(error.message);
        } finally {
            setChatLoading(false);
        }
    }

    // --------------------------------
    // Predictions for current match
    // --------------------------------

    async function predict(bucket) {
        if (!token) {
            setNotice(
                'Please log in before submitting a prediction.'
            );
            return;
        }

        if (secondInningsComplete) {
            setNotice(
                'Predictions are closed because the match is complete.'
            );
            return;
        }

        setPredictionLoading(true);

        try {
            const nextOver = Math.ceil(
                currentLegal / 6
            );

            await request(
                `/api/matches/${encodeURIComponent(matchId)}/predictions`,
                {
                    method: 'POST',
                    body: JSON.stringify({
                        innings: currentInnings,
                        over: nextOver,
                        bucket
                    })
                }
            );

            setNotice(
                'Prediction submitted successfully.'
            );

        } catch (error) {
            setNotice(error.message);
        } finally {
            setPredictionLoading(false);
        }
    }

    // --------------------------------
    // UI
    // --------------------------------

    return (
        <main>
            <header>
                <div className="brand">
                    🏏 Krikbuzz <span>{matchStatus}</span>
                </div>

                <div
                    className="live"
                    role="status"
                    aria-live="polite"
                >
                    {notice}
                </div>
            </header>

            <section className="hero">
                <p className="eyebrow">
                    T20 · {matchId.toUpperCase()} · LIVE SCORE CENTRE
                </p>

                <h1>Every ball. Every moment.</h1>

                <p>
                    Stay in the game with live scores, fan predictions
                    and match intelligence.
                </p>
            </section>

            <section className="score card">
                <div>
                    <small>
                        {matchStatus} · INNINGS {currentInnings}
                    </small>

                    <h2>
                        {currentInnings === 1
                            ? 'IND Demo vs World XI'
                            : 'World XI vs IND Demo'}
                    </h2>

                    <div className="scoreline">
                        {currentRuns}/{currentWickets}
                    </div>

                    <p>
                        {overs} overs
                        <span> · </span>
                        RR {runRate}
                    </p>

                    {currentInnings === 2 && (
                        <div className="target-info">
                            Target: {target} runs
                            <br />

                            {secondInningsComplete
                                ? result
                                : `${runsRequired} runs required from ${ballsRemaining} balls`}
                        </div>
                    )}

                    {currentInnings === 1 &&
                        firstInningsComplete && (
                            <p>
                                First innings completed. Starting the chase…
                            </p>
                        )}
                </div>

                <div className="pulse">
                    ● {matchStatus}
                </div>
            </section>

            <section className="card innings-summary">
                <h2>Match scoreboard</h2>

                <div className="innings-row">
                    <div>
                        <strong>IND Demo</strong>
                        <p>First innings</p>
                    </div>

                    <strong>
                        {firstLast
                            ? `${firstScore}/${firstWickets}`
                            : 'Yet to bat'}
                    </strong>
                </div>

                <div className="innings-row">
                    <div>
                        <strong>World XI</strong>
                        <p>Second innings</p>
                    </div>

                    <strong>
                        {secondLast
                            ? `${secondScore}/${secondWickets}`
                            : 'Yet to bat'}
                    </strong>
                </div>
            </section>

            <div className="layout">
                <section className="card">
                    <div className="sectionhead">
                        <h2>Ball-by-ball commentary</h2>
                        <span>Newest first</span>
                    </div>

                    {balls.length === 0 ? (
                        <p className="muted">
                            Waiting for the first delivery…
                        </p>
                    ) : (
                        <div className="feed">
                            {[...balls]
                                .reverse()
                                .slice(0, 40)
                                .map(ball => (
                                    <article
                                        className="ball"
                                        key={ball.seq}
                                    >
                                        <small>
                                            Innings {ball.innings}
                                        </small>

                                        <strong>
                                            {ball.overNumber}.{ball.ballInOver}
                                        </strong>

                                        <span
                                            className={
                                                ball.wicket ? 'wicket' : ''
                                            }
                                        >
                                            {ball.wicket
                                                ? 'WICKET'
                                                : ball.runs === 0
                                                    ? 'DOT BALL'
                                                    : `+${ball.runs} RUNS`}
                                        </span>

                                        <p>{ball.commentary}</p>
                                    </article>
                                ))}
                        </div>
                    )}
                </section>

                <aside>
                    <section className="card">
                        <h2>Predict the next over</h2>

                        <p className="muted">
                            Choose the total runs bucket.
                        </p>

                        <div className="choices">
                            {['0-5', '6-10', '11+'].map(bucket => (
                                <button
                                    type="button"
                                    onClick={() => predict(bucket)}
                                    key={bucket}
                                    disabled={
                                        !token ||
                                        predictionLoading ||
                                        secondInningsComplete
                                    }
                                >
                                    {bucket}
                                </button>
                            ))}
                        </div>

                        {!token && (
                            <small>
                                Log in to submit a prediction.
                            </small>
                        )}

                        <small>
                            Innings {currentInnings} · One prediction per fan per over.
                            Locks when the over starts.
                        </small>
                    </section>

                    <section className="card">
                        <h2>Ask the match ✨</h2>

                        <input
                            value={question}
                            onChange={event =>
                                setQuestion(event.target.value)
                            }
                            onKeyDown={event => {
                                if (event.key === 'Enter') {
                                    ask();
                                }
                            }}
                            aria-label="Ask a match question"
                            placeholder="Ask about the current match…"
                        />

                        <button
                            type="button"
                            className="primary"
                            onClick={ask}
                            disabled={
                                askLoading ||
                                !question.trim()
                            }
                        >
                            {askLoading ? 'Thinking…' : 'Ask AI'}
                        </button>

                        {answer && (
                            <p className="answer">
                                {answer}
                            </p>
                        )}
                    </section>

                    <section className="card">
                        <h2>Fan chat</h2>

                        <input
                            value={chat}
                            onChange={event =>
                                setChat(event.target.value)
                            }
                            onKeyDown={event => {
                                if (event.key === 'Enter') {
                                    sendChat();
                                }
                            }}
                            placeholder="Send a message…"
                            aria-label="Chat message"
                            maxLength={500}
                        />

                        <button
                            type="button"
                            className="primary"
                            onClick={sendChat}
                            disabled={
                                !token ||
                                !chat.trim() ||
                                chatLoading
                            }
                        >
                            {chatLoading
                                ? 'Sending…'
                                : 'Send message'}
                        </button>

                        {!token && (
                            <small>Log in to chat.</small>
                        )}
                    </section>
                </aside>
            </div>

            <section className="card auth">
                <h2>Fan account</h2>

                {token && user ? (
                    <div className="authrow">
                        <p>
                            Signed in as <strong>{user.name}</strong>
                            {' '}({user.email})
                        </p>

                        <button
                            type="button"
                            onClick={logout}
                        >
                            Log out
                        </button>
                    </div>
                ) : (
                    <div className="authrow">
                        <input
                            value={name}
                            onChange={event =>
                                setName(event.target.value)
                            }
                            placeholder="Name (for sign up)"
                            aria-label="Name"
                            autoComplete="name"
                        />

                        <input
                            type="email"
                            value={email}
                            onChange={event =>
                                setEmail(event.target.value)
                            }
                            placeholder="Email"
                            aria-label="Email"
                            autoComplete="email"
                        />

                        <input
                            type="password"
                            value={password}
                            onChange={event =>
                                setPassword(event.target.value)
                            }
                            placeholder="Password (8+ characters)"
                            aria-label="Password"
                            autoComplete="current-password"
                        />

                        <button
                            type="button"
                            onClick={() => auth('/api/auth/signup')}
                            disabled={authLoading}
                        >
                            {authLoading
                                ? 'Please wait…'
                                : 'Sign up'}
                        </button>

                        <button
                            type="button"
                            className="primary"
                            onClick={() => auth('/api/auth/login')}
                            disabled={authLoading}
                        >
                            {authLoading
                                ? 'Please wait…'
                                : 'Log in'}
                        </button>
                    </div>
                )}
            </section>

            <footer>
                Krikbuzz Live · Demo data is simulated,
                not an official cricket feed.
            </footer>
        </main>
    );
}
