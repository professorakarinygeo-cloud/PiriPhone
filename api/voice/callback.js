module.exports = function (req, res) {
  if (req.method === "GET") {
    return res.status(200).json({
      status: "online",
      service: "PiriPhone Voice"
    });
  }

  if (req.method !== "POST") {
    return res.status(405).end();
  }

  const event = req.body || {};

  if (event.event === "ice") {
    return res.status(200).json({
      action: {
        name: "connectMxp",
        destination: {
          type: "username",
          endpoint: "piriphone"
        }
      }
    });
  }

  return res.status(200).json({});
};
