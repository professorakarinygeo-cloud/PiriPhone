module.exports = function(req, res) {
  if (req.method === "GET") return res.status(200).json({status:"online",service:"PiriPhone Voice",voiceConfigured:false});
  return res.status(503).json({error:"Voice callback authentication not configured"});
};
